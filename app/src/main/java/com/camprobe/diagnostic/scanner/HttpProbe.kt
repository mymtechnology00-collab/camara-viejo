package com.camprobe.diagnostic.scanner

import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket

data class HttpProbeResult(
    val responded: Boolean,
    val statusCode: Int?,
    val statusLine: String?,
    val server: String?,
    val title: String?,
    val contentType: String?,
    val authRequired: Boolean,
    val authScheme: String?,
    val location: String?,
    val tlsFailure: Boolean = false,
    val error: String? = null,
    val hlsUrls: List<String> = emptyList(),
    val videoHint: Boolean = false,
    val webrtcHint: Boolean = false
)

object HttpProbe {
    fun probeHttp(host: String, port: Int, timeoutMs: Int = 1800): HttpProbeResult {
        return try {
            Socket().use { socket ->
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                val request = "GET / HTTP/1.1\r\nHost: $host:$port\r\nUser-Agent: CamProbe/1.0\r\nAccept: */*\r\nConnection: close\r\n\r\n"
                socket.getOutputStream().apply {
                    write(request.toByteArray(Charsets.UTF_8))
                    flush()
                }
                val raw = readLimited(socket.getInputStream(), 24 * 1024).toString(Charsets.UTF_8)
                parse(raw)
            }
        } catch (e: SocketTimeoutException) {
            HttpProbeResult(false, null, null, null, null, null, false, null, null, error = "Sin respuesta HTTP en ${timeoutMs} ms")
        } catch (e: Exception) {
            HttpProbeResult(false, null, null, null, null, null, false, null, null, error = "Error HTTP: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * HTTPS con validación TLS por defecto. Si el certificado local es autofirmado o no coincide,
     * se informa el fallo de TLS; nunca se desactiva la verificación.
     */
    fun probeHttps(host: String, port: Int, timeoutMs: Int = 2200): HttpProbeResult {
        return try {
            val context = SSLContext.getDefault()
            val plain = context.socketFactory.createSocket() as SSLSocket
            plain.use { socket ->
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                val params = socket.sslParameters
                params.endpointIdentificationAlgorithm = "HTTPS"
                socket.sslParameters = params
                socket.startHandshake()
                val request = "GET / HTTP/1.1\r\nHost: $host:$port\r\nUser-Agent: CamProbe/1.0\r\nAccept: */*\r\nConnection: close\r\n\r\n"
                socket.getOutputStream().apply {
                    write(request.toByteArray(Charsets.UTF_8))
                    flush()
                }
                val raw = readLimited(socket.getInputStream(), 24 * 1024).toString(Charsets.UTF_8)
                parse(raw)
            }
        } catch (e: SSLHandshakeException) {
            HttpProbeResult(
                false, null, null, null, null, null, false, null, null,
                tlsFailure = true,
                error = "Handshake TLS fallido (certificado autofirmado, caducado o nombre no coincide): ${e.message?.take(160)}"
            )
        } catch (e: SocketTimeoutException) {
            HttpProbeResult(false, null, null, null, null, null, false, null, null, error = "Sin respuesta HTTPS en ${timeoutMs} ms")
        } catch (e: Exception) {
            HttpProbeResult(false, null, null, null, null, null, false, null, null, error = "Error HTTPS: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun parse(raw: String): HttpProbeResult {
        if (raw.isEmpty()) {
            return HttpProbeResult(false, null, null, null, null, null, false, null, null, error = "Respuesta vacía")
        }
        if (raw.startsWith("RTSP/", ignoreCase = false)) {
            return HttpProbeResult(false, null, null, null, null, null, false, null, null, error = "El puerto respondió RTSP, no HTTP")
        }
        val normalized = raw.replace("\r\n", "\n")
        val headerPart = normalized.substringBefore("\n\n", normalized)
        val body = normalized.substringAfter("\n\n", "")
        val lines = headerPart.split("\n")
        val statusLine = lines.firstOrNull()?.trim().orEmpty()
        if (!statusLine.startsWith("HTTP/")) {
            return HttpProbeResult(false, null, null, null, null, null, false, null, null, error = "La respuesta no es HTTP")
        }
        val statusCode = statusLine.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull()
        val headers = mutableMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase()
                val value = line.substring(idx + 1).trim()
                headers[key] = if (headers.containsKey(key)) headers[key] + ", " + value else value
            }
        }
        val challenge = headers["www-authenticate"] ?: headers["proxy-authenticate"]
        val scheme = challenge?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.take(24)
        val contentType = headers["content-type"]?.take(120)
        val hls = Regex("(?i)(?:https?://[^\"'\\s<>]+?\\.m3u8(?:\\?[^\"'\\s<>]*)?|/[A-Za-z0-9_./-]+\\.m3u8(?:\\?[^\"'\\s<>]*)?)").findAll(body)
            .map { it.value }.distinct().take(3).toList()
        val videoHint = contentType?.startsWith("video/", true) == true ||
            contentType?.startsWith("multipart/x-mixed-replace", true) == true ||
            body.contains("<video", ignoreCase = true)
        val webrtcHint = body.contains("RTCPeerConnection", ignoreCase = true) || body.contains("webrtc", ignoreCase = true)
        return HttpProbeResult(
            responded = true,
            statusCode = statusCode,
            statusLine = statusLine.take(160),
            server = headers["server"]?.take(140),
            title = extractTitle(body),
            contentType = contentType,
            authRequired = statusCode == 401 || statusCode == 407 || challenge != null,
            authScheme = scheme,
            location = headers["location"]?.take(160),
            hlsUrls = hls,
            videoHint = videoHint,
            webrtcHint = webrtcHint
        )
    }

    private fun extractTitle(body: String): String? {
        val match = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(body) ?: return null
        return decodeEntities(match.groupValues[1])
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(120)
            .ifBlank { null }
    }

    private fun decodeEntities(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")

    private fun readLimited(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        try {
            while (out.size() < maxBytes) {
                val read = input.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
                if (out.size() >= maxBytes) break
            }
        } catch (_: SocketTimeoutException) {
            // Se conserva lo recibido.
        }
        return out.toByteArray()
    }
}
