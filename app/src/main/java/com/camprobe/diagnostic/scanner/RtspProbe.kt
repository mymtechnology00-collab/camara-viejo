package com.camprobe.diagnostic.scanner

import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

data class RtspProbeResult(
    val method: String,
    val responded: Boolean,
    val statusCode: Int?,
    val statusLine: String?,
    val publicMethods: List<String>,
    val authRequired: Boolean,
    val authScheme: String?,
    val server: String?,
    val hasVideoMedia: Boolean,
    val error: String?,
    val videoCodecs: List<String> = emptyList(),
    val audioCodecs: List<String> = emptyList(),
    val resolution: String? = null,
    val sdpControl: String? = null
)

object RtspProbe {
    fun probe(
        host: String,
        port: Int,
        method: String = "OPTIONS",
        path: String = "/",
        timeoutMs: Int = 1500
    ): RtspProbeResult {
        val request = buildString {
            append("$method rtsp://$host:$port$path RTSP/1.0\r\n")
            append("CSeq: 1\r\n")
            append("User-Agent: CamProbe/1.0\r\n")
            if (method == "DESCRIBE") append("Accept: application/sdp\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        return try {
            Socket().use { socket ->
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                socket.getOutputStream().apply {
                    write(request.toByteArray(Charsets.UTF_8))
                    flush()
                }
                val raw = readLimited(socket.getInputStream(), 24 * 1024).toString(Charsets.UTF_8)
                RtspProbe.parseResponse(method, raw)
            }
        } catch (e: SocketTimeoutException) {
            RtspProbeResult(method, false, null, null, emptyList(), false, null, null, false, "Sin respuesta RTSP en ${timeoutMs} ms")
        } catch (e: Exception) {
            RtspProbeResult(method, false, null, null, emptyList(), false, null, null, false, "Error RTSP: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun parseResponse(method: String, raw: String): RtspProbeResult {
        val normalized = raw.replace("\r\n", "\n")
        val headerPart = normalized.substringBefore("\n\n", normalized)
        val body = normalized.substringAfter("\n\n", "")
        val lines = headerPart.split("\n")
        val statusLine = lines.firstOrNull()?.trim().orEmpty()
        if (!statusLine.startsWith("RTSP/")) {
            return RtspProbeResult(method, false, null, statusLine.take(120).ifBlank { null }, emptyList(), false, null, null, false, "La respuesta no es RTSP")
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
        val publicMethods = headers["public"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val challenge = headers["www-authenticate"] ?: headers["proxy-authenticate"]
        val scheme = challenge?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.take(24)
        val sdpSummary = if (body.isNotBlank()) SdpParser.parse(body) else null
        val hasVideo = sdpSummary?.hasVideo == true
        return RtspProbeResult(
            method = method,
            responded = true,
            statusCode = statusCode,
            statusLine = statusLine.take(160),
            publicMethods = publicMethods,
            authRequired = statusCode == 401 || statusCode == 403 || challenge != null,
            authScheme = scheme,
            server = headers["server"]?.take(120),
            hasVideoMedia = hasVideo,
            error = null,
            videoCodecs = sdpSummary?.videoCodecs.orEmpty(),
            audioCodecs = sdpSummary?.audioCodecs.orEmpty(),
            resolution = sdpSummary?.resolution,
            sdpControl = sdpSummary?.control
        )
    }

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        try {
            while (out.size() < maxBytes) {
                val read = input.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
                if (out.size() >= maxBytes) break
            }
        } catch (_: SocketTimeoutException) {
            // Se conserva lo recibido hasta el timeout.
        }
        return out.toByteArray()
    }
}
