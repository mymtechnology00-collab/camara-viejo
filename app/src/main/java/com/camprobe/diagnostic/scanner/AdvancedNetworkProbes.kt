package com.camprobe.diagnostic.scanner

import android.util.Base64
import com.camprobe.diagnostic.util.Ipv4Utils
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.UUID
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket

data class SsdpService(
    val sourceIp: String,
    val st: String?,
    val usn: String?,
    val server: String?,
    val location: String?,
    val friendlyName: String? = null,
    val manufacturer: String? = null,
    val modelName: String? = null,
    val deviceType: String? = null
)

object SsdpProbe {
    fun discover(localIp: String? = null, timeoutMs: Int = 2600): List<SsdpService> {
        val found = LinkedHashMap<String, SsdpService>()
        var socket: DatagramSocket? = null
        try {
            val ds: DatagramSocket = try {
                val bound = DatagramSocket(null)
                bound.reuseAddress = true
                bound.broadcast = true
                if (!localIp.isNullOrBlank()) bound.bind(InetSocketAddress(localIp, 0)) else bound.bind(InetSocketAddress(0))
                bound.soTimeout = 500
                bound
            } catch (_: Exception) {
                DatagramSocket().apply { soTimeout = 500 }
            }
            socket = ds
            val payload = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: ssdp:all\r\nUSER-AGENT: CamProbe/2.0 UPnP/1.1\r\n\r\n".toByteArray(Charsets.UTF_8)
            ds.send(DatagramPacket(payload, payload.size, InetAddress.getByName("239.255.255.250"), 1900))
            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(8192)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    ds.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val base = parseResponse(text, packet.address?.hostAddress ?: "?") ?: continue
                    val described = base.location?.let { fetchDescription(it) }
                    val service = base.copy(
                        friendlyName = described?.get("friendlyName"),
                        manufacturer = described?.get("manufacturer"),
                        modelName = described?.get("modelName"),
                        deviceType = described?.get("deviceType")
                    )
                    val key = service.usn ?: service.location ?: "${service.sourceIp}|${service.st}"
                    found.putIfAbsent(key, service)
                } catch (_: SocketTimeoutException) {
                    // seguir escuchando hasta el plazo
                } catch (_: Exception) {
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
        return found.values.toList()
    }

    fun parseResponse(text: String, sourceIp: String): SsdpService? {
        val lines = text.replace("\r\n", "\n").split("\n")
        if (lines.isEmpty() || !lines[0].startsWith("HTTP/", ignoreCase = true)) return null
        val headers = mutableMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }
        return SsdpService(
            sourceIp = sourceIp,
            st = headers["st"]?.take(160),
            usn = headers["usn"]?.take(200),
            server = headers["server"]?.take(160),
            location = headers["location"]?.take(300)
        )
    }

    private fun fetchDescription(location: String): Map<String, String>? {
        val url = runCatching { URL(location) }.getOrNull() ?: return null
        if (!url.protocol.equals("http", true) && !url.protocol.equals("https", true)) return null
        val host = url.host ?: return null
        if (!Ipv4Utils.isPrivate(host) && host != "127.0.0.1") return null
        var connection: HttpURLConnection? = null
        return try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 1200
                readTimeout = 1500
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "CamProbe/2.0")
            }
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                while (out.size() < 64 * 1024) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                }
                out.toString("UTF-8")
            }
            mapOf(
                "friendlyName" to xmlTag(body, "friendlyName"),
                "manufacturer" to xmlTag(body, "manufacturer"),
                "modelName" to xmlTag(body, "modelName"),
                "deviceType" to xmlTag(body, "deviceType")
            ).filterValues { it != null }.mapValues { it.value!! }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun xmlTag(xml: String, tag: String): String? {
        val m = Regex("<(?:[A-Za-z0-9_.-]+:)?$tag(?:\\s[^>]*)?>(.*?)</(?:[A-Za-z0-9_.-]+:)?$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(xml) ?: return null
        return m.groupValues[1].replace(Regex("<[^>]+>"), " ").replace("&amp;", "&").replace(Regex("\\s+"), " ").trim().take(160).ifBlank { null }
    }
}

data class MdnsRecord(
    val name: String,
    val type: Int,
    val value: String? = null,
    val port: Int? = null,
    val target: String? = null,
    val address: String? = null,
    val txt: String? = null
)

data class MdnsService(
    val serviceType: String,
    val instance: String,
    val host: String? = null,
    val port: Int? = null,
    val addresses: List<String> = emptyList(),
    val txt: String? = null
)

object MdnsProbe {
    private val SERVICE_TYPES = listOf(
        "_services._dns-sd._udp.local",
        "_http._tcp.local",
        "_https._tcp.local",
        "_rtsp._tcp.local",
        "_onvif._tcp.local",
        "_googlecast._tcp.local",
        "_axis-video._tcp.local"
    )

    fun discover(localIp: String? = null, timeoutMs: Int = 2600): List<MdnsService> {
        val records = mutableListOf<MdnsRecord>()
        var socket: DatagramSocket? = null
        try {
            val ds: DatagramSocket = try {
                val bound = DatagramSocket(null)
                bound.reuseAddress = true
                bound.broadcast = true
                if (!localIp.isNullOrBlank()) bound.bind(InetSocketAddress(localIp, 0)) else bound.bind(InetSocketAddress(0))
                bound.soTimeout = 500
                bound
            } catch (_: Exception) {
                DatagramSocket().apply { soTimeout = 500 }
            }
            socket = ds
            val query = buildQuery(SERVICE_TYPES)
            ds.send(DatagramPacket(query, query.size, InetAddress.getByName("224.0.0.251"), 5353))
            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    ds.receive(packet)
                    records.addAll(parseDnsResponse(packet.data, packet.length))
                } catch (_: SocketTimeoutException) {
                } catch (_: Exception) {
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
        return toServices(records)
    }

    fun toServices(records: List<MdnsRecord>): List<MdnsService> {
        val ptrs = records.filter { it.type == 12 && it.value != null }
        val srv = records.filter { it.type == 33 }
        val addresses = records.filter { it.type == 1 && it.address != null }
        val txts = records.filter { it.type == 16 && it.txt != null }
        val result = LinkedHashMap<String, MdnsService>()
        ptrs.filter { it.name != "_services._dns-sd._udp.local" }.forEach { ptr ->
            val instance = ptr.value!!
            val serviceType = ptr.name
            val srvRec = srv.firstOrNull { it.name == instance }
            val host = srvRec?.target
            val ips = addresses.filter { it.name == host }.mapNotNull { it.address }.distinct()
            val txt = txts.firstOrNull { it.name == instance }?.txt
            val key = "$instance|${srvRec?.port ?: 0}"
            result.putIfAbsent(key, MdnsService(serviceType, instance, host, srvRec?.port, ips, txt))
        }
        // Si solo llegaron SRV/TXT sin PTR, se registran igualmente.
        srv.forEach { s ->
            if (result.values.none { it.instance == s.name }) {
                val ips = addresses.filter { it.name == s.target }.mapNotNull { it.address }.distinct()
                result["${s.name}|${s.port ?: 0}"] = MdnsService("desconocido", s.name ?: "?", s.target, s.port, ips, txts.firstOrNull { it.name == s.name }?.txt)
            }
        }
        return result.values.toList()
    }

    fun parseDnsResponse(data: ByteArray, length: Int): List<MdnsRecord> {
        if (length < 12) return emptyList()
        val records = mutableListOf<MdnsRecord>()
        var pos = 12
        val qd = u16(data, 4)
        val an = u16(data, 6)
        val ns = u16(data, 8)
        val ar = u16(data, 10)
        try {
            repeat(qd) {
                val r = readName(data, pos, length)
                pos = r.second + 4
            }
            repeat(an + ns + ar) {
                val nameRes = readName(data, pos, length)
                val name = nameRes.first
                pos = nameRes.second
                if (pos + 10 > length) return@repeat
                val type = u16(data, pos)
                val rdlen = u16(data, pos + 8)
                val rdata = pos + 10
                if (rdata + rdlen > length) return@repeat
                when (type) {
                    1 -> if (rdlen == 4) {
                        records.add(MdnsRecord(name, type, address = "${data[rdata].toInt() and 0xFF}.${data[rdata + 1].toInt() and 0xFF}.${data[rdata + 2].toInt() and 0xFF}.${data[rdata + 3].toInt() and 0xFF}"))
                    }
                    12 -> {
                        val target = readName(data, rdata, length).first
                        records.add(MdnsRecord(name, type, value = target))
                    }
                    16 -> {
                        var p = rdata
                        val parts = mutableListOf<String>()
                        while (p < rdata + rdlen) {
                            val len = data[p].toInt() and 0xFF
                            if (p + 1 + len > rdata + rdlen) break
                            parts.add(String(data, p + 1, len, Charsets.UTF_8))
                            p += 1 + len
                        }
                        records.add(MdnsRecord(name, type, txt = parts.joinToString(";").take(300)))
                    }
                    33 -> if (rdlen >= 6) {
                        val port = u16(data, rdata + 4)
                        val target = readName(data, rdata + 6, length).first
                        records.add(MdnsRecord(name, type, port = port, target = target))
                    }
                }
                pos = rdata + rdlen
            }
        } catch (_: Exception) {
            // Se devuelven los registros leídos hasta el error de formato.
        }
        return records
    }

    private fun buildQuery(names: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0, 0, 0, 0, 0, names.size.toByte(), 0, 0, 0, 0, 0, 0))
        names.forEach { name ->
            name.split('.').forEach { label ->
                val b = label.toByteArray(Charsets.UTF_8)
                out.write(b.size)
                out.write(b)
            }
            out.write(0)
            out.write(byteArrayOf(0, 12, 0, 1))
        }
        return out.toByteArray()
    }

    private fun readName(data: ByteArray, start: Int, length: Int): Pair<String, Int> {
        val labels = mutableListOf<String>()
        var pos = start
        var endPos = start
        var jumped = false
        var guard = 0
        while (pos < length && guard++ < 64) {
            val len = data[pos].toInt() and 0xFF
            if (len == 0) {
                if (!jumped) endPos = pos + 1
                break
            }
            if ((len and 0xC0) == 0xC0) {
                val ptr = ((len and 0x3F) shl 8) or (data[pos + 1].toInt() and 0xFF)
                if (!jumped) endPos = pos + 2
                jumped = true
                pos = ptr
                continue
            }
            if (pos + 1 + len > length) break
            labels.add(String(data, pos + 1, len, Charsets.UTF_8))
            pos += 1 + len
            if (!jumped) endPos = pos
        }
        return labels.joinToString(".") to endPos
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
}

data class MqttProbeResult(val responded: Boolean, val brokerConfirmed: Boolean, val detail: String, val responseTimeMs: Long? = null)

object MqttProbe {
    fun probe(host: String, port: Int = 1883, timeoutMs: Int = 1600): MqttProbeResult {
        val start = System.currentTimeMillis()
        var socket: Socket? = null
        return try {
            socket = if (port == 8883) {
                (javax.net.ssl.SSLContext.getDefault().socketFactory.createSocket() as SSLSocket).apply {
                    soTimeout = timeoutMs
                    connect(InetSocketAddress(host, port), timeoutMs)
                    val params = sslParameters
                    params.endpointIdentificationAlgorithm = "HTTPS"
                    sslParameters = params
                    startHandshake()
                }
            } else {
                Socket().apply {
                    soTimeout = timeoutMs
                    connect(InetSocketAddress(host, port), timeoutMs)
                }
            }
            val clientId = "camprobe-" + UUID.randomUUID().toString().take(8)
            val clientBytes = clientId.toByteArray(Charsets.UTF_8)
            val body = ByteArrayOutputStream()
            body.write(byteArrayOf(0x00, 0x04, 'M'.code.toByte(), 'Q'.code.toByte(), 'T'.code.toByte(), 'T'.code.toByte(), 0x04, 0x02, 0x00, 0x3C))
            body.write((clientBytes.size shr 8) and 0xFF)
            body.write(clientBytes.size and 0xFF)
            body.write(clientBytes)
            val payload = body.toByteArray()
            val packet = ByteArrayOutputStream()
            packet.write(0x10)
            packet.write(payload.size)
            packet.write(payload)
            socket.getOutputStream().apply { write(packet.toByteArray()); flush() }
            val response = ByteArray(4)
            val read = try { socket.getInputStream().read(response) } catch (_: SocketTimeoutException) { -1 }
            val elapsed = System.currentTimeMillis() - start
            if (read >= 2 && (response[0].toInt() and 0xFF) == 0x20) {
                val rc = response[1].toInt() and 0xFF
                MqttProbeResult(true, true, "CONNACK MQTT recibido (código $rc) en $port; broker MQTT confirmado sin autenticación.", elapsed)
            } else if (read >= 1) {
                MqttProbeResult(true, false, "El puerto $port respondió bytes que no son CONNACK MQTT (0x%02X).".format(response[0].toInt() and 0xFF), elapsed)
            } else {
                MqttProbeResult(false, false, "Sin respuesta MQTT en $port (${timeoutMs} ms).", elapsed)
            }
        } catch (e: SSLHandshakeException) {
            MqttProbeResult(false, false, "Handshake TLS fallido en $port: ${e.message?.take(120)}", System.currentTimeMillis() - start)
        } catch (e: Exception) {
            MqttProbeResult(false, false, "Error MQTT en $port: ${e.message?.take(120) ?: e.javaClass.simpleName}", System.currentTimeMillis() - start)
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }
}

data class WebSocketProbeResult(val responded: Boolean, val upgraded: Boolean, val statusCode: Int?, val detail: String)

object WebSocketProbe {
    fun probe(host: String, port: Int, path: String = "/", timeoutMs: Int = 1600): WebSocketProbeResult {
        var socket: Socket? = null
        return try {
            socket = Socket().apply {
                soTimeout = timeoutMs
                connect(InetSocketAddress(host, port), timeoutMs)
            }
            val key = Base64.encodeToString(ByteArray(16) { (it + 1).toByte() }, Base64.NO_WRAP)
            val request = "GET $path HTTP/1.1\r\nHost: $host:$port\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\nUser-Agent: CamProbe/2.0\r\n\r\n"
            socket.getOutputStream().apply { write(request.toByteArray(Charsets.UTF_8)); flush() }
            val buffer = ByteArray(2048)
            val read = socket.getInputStream().read(buffer)
            if (read <= 0) return WebSocketProbeResult(false, false, null, "Sin respuesta al handshake WebSocket")
            val text = String(buffer, 0, read, Charsets.UTF_8)
            val first = text.lineSequence().firstOrNull()?.trim() ?: ""
            val code = first.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull()
            val upgraded = code == 101 && text.contains("upgrade", ignoreCase = true)
            val detail = when {
                upgraded -> "HTTP 101 Switching Protocols: WebSocket confirmado en $path"
                code != null && text.contains("websocket", ignoreCase = true) -> "HTTP $code menciona WebSocket pero no completó Upgrade en $path"
                else -> "HTTP ${code ?: "?"} sin Upgrade WebSocket en $path"
            }
            WebSocketProbeResult(read > 0, upgraded, code, detail)
        } catch (e: Exception) {
            WebSocketProbeResult(false, false, null, "Error WebSocket: ${e.message?.take(100) ?: e.javaClass.simpleName}")
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }
}

data class HlsResult(
    val confirmed: Boolean = false,
    val statusCode: Int? = null,
    val resolution: String? = null,
    val codecs: String? = null,
    val segments: Int = 0,
    val encrypted: Boolean = false,
    val audio: Boolean = false,
    val error: String? = null
)

object HlsProbe {
    fun probe(url: String, timeoutMs: Int = 2400): HlsResult {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            return HlsResult(error = "URL no HTTP")
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "CamProbe/2.0")
                setRequestProperty("Accept", "application/vnd.apple.mpegurl, application/x-mpegURL, */*")
            }
            val code = connection.responseCode
            if (code !in 200..299) return HlsResult(statusCode = code, error = "HTTP $code")
            val body = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                while (out.size() < 128 * 1024) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                }
                out.toString("UTF-8")
            }
            parsePlaylist(body).copy(statusCode = code)
        } catch (e: Exception) {
            HlsResult(error = e.message?.take(120) ?: e.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
    }

    fun parsePlaylist(text: String): HlsResult {
        val trimmed = text.trimStart('\uFEFF', '\n', '\r', ' ')
        if (!trimmed.startsWith("#EXTM3U")) return HlsResult(error = "No es una lista HLS (#EXTM3U ausente)")
        var resolution: String? = null
        var codecs: String? = null
        var segments = 0
        var encrypted = false
        var audio = false
        val streamInf = Regex("#EXT-X-STREAM-INF:([^\\r\\n]+)").find(trimmed)
        if (streamInf != null) {
            val attrs = streamInf.groupValues[1]
            Regex("RESOLUTION=([0-9]+x[0-9]+)").find(attrs)?.groupValues?.get(1)?.let { resolution = it }
            Regex("CODECS=\"([^\"]+)\"").find(attrs)?.groupValues?.get(1)?.let { codecs = it.take(120) }
        }
        segments = Regex("#EXTINF:").findAll(trimmed).count()
        encrypted = trimmed.contains("#EXT-X-KEY") && !trimmed.contains("METHOD=NONE")
        audio = trimmed.contains("TYPE=AUDIO", ignoreCase = true) || trimmed.contains("#EXT-X-MEDIA") && trimmed.contains("AUDIO", ignoreCase = true)
        return HlsResult(confirmed = true, resolution = resolution, codecs = codecs, segments = segments, encrypted = encrypted, audio = audio)
    }
}

data class SdpSummary(
    val hasVideo: Boolean = false,
    val hasAudio: Boolean = false,
    val videoCodecs: List<String> = emptyList(),
    val audioCodecs: List<String> = emptyList(),
    val resolution: String? = null,
    val control: String? = null
)

object SdpParser {
    fun parse(sdp: String): SdpSummary {
        var section = ""
        val video = LinkedHashSet<String>()
        val audio = LinkedHashSet<String>()
        var resolution: String? = null
        var control: String? = null
        sdp.replace("\r\n", "\n").split("\n").forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("m=video") -> section = "video"
                line.startsWith("m=audio") -> section = "audio"
                line.startsWith("m=") -> section = "other"
                line.startsWith("a=rtpmap:") && (section == "video" || section == "audio") -> {
                    val codec = line.substringAfter("a=rtpmap:").substringAfter(' ', "").substringBefore('/').trim()
                    if (codec.isNotBlank()) {
                        if (section == "video") video.add(codec.uppercase()) else audio.add(codec.uppercase())
                    }
                }
                line.startsWith("a=framesize:") -> if (resolution == null) {
                    val parts = line.substringAfter("a=framesize:").trim().split(Regex("\\s+"))
                    if (parts.size >= 2) resolution = parts[1].take(40)
                }
                line.startsWith("a=x-dimensions:") -> if (resolution == null) {
                    resolution = line.substringAfter("a=x-dimensions:").trim().take(40)
                }
                line.startsWith("a=control:") -> if (control == null) control = line.substringAfter("a=control:").trim().take(120)
            }
        }
        return SdpSummary(video.isNotEmpty(), audio.isNotEmpty(), video.toList(), audio.toList(), resolution, control)
    }
}
