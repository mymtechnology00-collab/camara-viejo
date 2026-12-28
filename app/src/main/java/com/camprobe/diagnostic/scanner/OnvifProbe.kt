package com.camprobe.diagnostic.scanner

import com.camprobe.diagnostic.domain.model.OnvifCredentials
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class OnvifDiscoveryDevice(
    val sourceIp: String,
    val endpointReference: String?,
    val types: String?,
    val scopes: String?,
    val xaddrs: List<String>
)

data class OnvifDeviceInfo(
    val manufacturer: String? = null,
    val model: String? = null,
    val firmware: String? = null,
    val serialNumber: String? = null,
    val hardwareId: String? = null
)

data class OnvifEndpointResult(
    val endpoint: String,
    val confirmed: Boolean,
    val authRequired: Boolean,
    val authWithCredentials: Boolean? = null,
    val statusCode: Int? = null,
    val deviceInfo: OnvifDeviceInfo? = null,
    val mediaSupported: Boolean? = null,
    val ptzSupported: Boolean? = null,
    val evidence: String,
    val error: String? = null
)

data class OnvifMediaResult(
    val status: String,
    val streamUri: String? = null,
    val profiles: List<String> = emptyList(),
    val detail: String
)

object OnvifProbe {
    private const val DISCOVERY_ADDRESS = "239.255.255.250"
    private const val DISCOVERY_PORT = 3702
    private const val DEVICE_NS = "http://www.onvif.org/ver10/device/wsdl"

    fun discoveryProbeXml(messageId: String = "uuid:${UUID.randomUUID()}"): String =
        """<?xml version="1.0" encoding="UTF-8"?>
<e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope"
 xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing"
 xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery"
 xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
 <e:Header>
  <w:MessageID>$messageId</w:MessageID>
  <w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>
  <w:Action e:mustUnderstand="true">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action>
 </e:Header>
 <e:Body><d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe></e:Body>
</e:Envelope>"""

    fun discover(localIp: String? = null, timeoutMs: Int = 3000): List<OnvifDiscoveryDevice> {
        val found = LinkedHashMap<String, OnvifDiscoveryDevice>()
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
            val payload = discoveryProbeXml().toByteArray(Charsets.UTF_8)
            val target = InetAddress.getByName(DISCOVERY_ADDRESS)
            ds.send(DatagramPacket(payload, payload.size, target, DISCOVERY_PORT))
            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(8192)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    ds.receive(packet)
                    val xml = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val source = packet.address?.hostAddress ?: "?"
                    val parsed = parseDiscoveryResponse(xml, source)
                    if (parsed != null) {
                        val key = parsed.xaddrs.firstOrNull() ?: "${parsed.sourceIp}|${parsed.endpointReference ?: parsed.types}"
                        found.putIfAbsent(key, parsed)
                    }
                } catch (_: SocketTimeoutException) {
                    // Se sigue escuchando hasta el plazo total.
                } catch (_: Exception) {
                    break
                }
            }
        } catch (_: Exception) {
            // Se devuelve lo encontrado hasta el momento.
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
        return found.values.toList()
    }

    fun parseDiscoveryResponse(xml: String, sourceIp: String): OnvifDiscoveryDevice? {
        // Solo respuestas ProbeMatch/ProbeMatches. Un Probe entrante de otro equipo no es evidencia de que el emisor sea ONVIF.
        if (!xml.contains("ProbeMatch", ignoreCase = true)) return null
        val xaddrs = xmlValue(xml, "XAddrs")
            ?.split(Regex("\\s+"))
            ?.map { it.trim() }
            ?.filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?: emptyList()
        val endpointRef = firstTagValue(xml, "Address")
        return OnvifDiscoveryDevice(
            sourceIp = sourceIp,
            endpointReference = endpointRef?.take(200),
            types = xmlValue(xml, "Types")?.take(200),
            scopes = xmlValue(xml, "Scopes")?.take(400),
            xaddrs = xaddrs.take(8)
        )
    }

    fun probeEndpoint(
        endpointUrl: String,
        credentials: OnvifCredentials? = null,
        timeoutMs: Int = 2600
    ): OnvifEndpointResult {
        if (!endpointUrl.startsWith("http://", true) && !endpointUrl.startsWith("https://", true)) {
            return OnvifEndpointResult(endpointUrl, false, false, evidence = "Endpoint no HTTP", error = "Esquema no soportado")
        }
        val systemBody = """<GetSystemDateAndTime xmlns="$DEVICE_NS"/>"""
        val system = postSoap(endpointUrl, systemBody, "$DEVICE_NS/GetSystemDateAndTime", null, timeoutMs)
        if (system.error != null) {
            return OnvifEndpointResult(
                endpointUrl, false, false,
                statusCode = system.code,
                evidence = "Sin respuesta SOAP del endpoint ONVIF",
                error = system.error
            )
        }
        val body = system.body
        val onvifNamespace = body.contains("onvif.org/ver10", ignoreCase = true) || body.contains("onvif.org/ver20", ignoreCase = true)
        val hasSoapEnvelope = body.contains("Envelope", ignoreCase = true) && body.contains("Body", ignoreCase = true)
        val fault = body.contains(":Fault", ignoreCase = true) || body.contains("<Fault", ignoreCase = true)
        val systemDateOk = system.code == 200 && !fault && hasSoapEnvelope &&
            body.contains("GetSystemDateAndTimeResponse", ignoreCase = true)
        var authRequired = system.code == 401 || system.code == 403 || system.authChallenge
        val confirmedBySystem = systemDateOk
        // Un 401/403 solo identifica ONVIF si el cuerpo es un SOAP Fault con namespace ONVIF, no una página HTML cualquiera.
        val confirmedByFault = authRequired && hasSoapEnvelope && onvifNamespace
        var confirmed = confirmedBySystem || confirmedByFault

        if (!confirmed) {
            val detail = if (system.code == 200) {
                "Respuesta HTTP 200 sin una operación ONVIF reconocible"
            } else {
                "HTTP ${system.code ?: "?"}: ${body.take(160).replace(Regex("\\s+"), " ")}"
            }
            return OnvifEndpointResult(
                endpointUrl, false, authRequired, statusCode = system.code,
                evidence = "El endpoint no confirmó ONVIF", error = detail
            )
        }

        var authWithCredentials: Boolean? = null
        var deviceInfo: OnvifDeviceInfo? = null
        var mediaSupported: Boolean? = null
        var ptzSupported: Boolean? = null
        val evidenceParts = mutableListOf<String>()
        evidenceParts.add(
            when {
                confirmedBySystem -> "GetSystemDateAndTime SOAP 1.2 respondió correctamente (HTTP ${system.code})"
                else -> "Endpoint respondió HTTP ${system.code} con contenido SOAP de ONVIF (autenticación requerida)"
            }
        )

        if (credentials != null && credentials.username.isNotBlank()) {
            val infoBody = """<GetDeviceInformation xmlns="$DEVICE_NS"/>"""
            val info = postSoap(endpointUrl, infoBody, "$DEVICE_NS/GetDeviceInformation", credentials, timeoutMs)
            if (info.authChallenge) authRequired = true
            if (info.code == 401 || info.code == 403) {
                authWithCredentials = false
                evidenceParts.add("Credenciales ONVIF rechazadas (HTTP ${info.code})")
            } else if (info.code == 200 && info.body.contains("GetDeviceInformationResponse", ignoreCase = true)) {
                authWithCredentials = true
                deviceInfo = parseDeviceInformation(info.body)
                evidenceParts.add(
                    "GetDeviceInformation aceptado" +
                        (deviceInfo?.manufacturer?.let { " (fabricante: $it)" } ?: "")
                )
            } else {
                authWithCredentials = false
                evidenceParts.add("GetDeviceInformation no devolvió información válida (HTTP ${info.code ?: "?"})")
            }
            val capsBody = """<GetCapabilities xmlns="$DEVICE_NS"><Category>All</Category></GetCapabilities>"""
            val caps = postSoap(endpointUrl, capsBody, "$DEVICE_NS/GetCapabilities", credentials, timeoutMs)
            if (caps.authChallenge) authRequired = true
            if (caps.code == 200 && caps.body.contains("GetCapabilitiesResponse", ignoreCase = true)) {
                mediaSupported = containsElement(caps.body, "Media")
                ptzSupported = containsElement(caps.body, "PTZ")
                evidenceParts.add(
                    "GetCapabilities: Media=" + when (mediaSupported) { true -> "anunciado"; false -> "no anunciado"; null -> "?" } +
                        ", PTZ=" + when (ptzSupported) { true -> "anunciado"; false -> "no anunciado"; null -> "?" }
                )
            }
        }
        val evidence = evidenceParts.joinToString("; ")
        return OnvifEndpointResult(
            endpoint = endpointUrl,
            confirmed = confirmed,
            authRequired = authRequired || authWithCredentials == false,
            authWithCredentials = authWithCredentials,
            statusCode = system.code,
            deviceInfo = deviceInfo,
            mediaSupported = mediaSupported,
            ptzSupported = ptzSupported,
            evidence = evidence
        )
    }

    fun queryMediaStream(
        endpointUrl: String,
        credentials: OnvifCredentials? = null,
        timeoutMs: Int = 2600
    ): OnvifMediaResult {
        val capsBody = """<GetCapabilities xmlns="$DEVICE_NS"><Category>All</Category></GetCapabilities>"""
        val caps = postSoap(endpointUrl, capsBody, "$DEVICE_NS/GetCapabilities", credentials, timeoutMs)
        if (caps.code == 401 || caps.code == 403) {
            return OnvifMediaResult("AUTH_REQUIRED", null, emptyList(), "GetCapabilities requiere autenticación (HTTP ${caps.code}); aporta credenciales ONVIF autorizadas.")
        }
        if (caps.code != 200 || !caps.body.contains("GetCapabilitiesResponse", ignoreCase = true)) {
            return OnvifMediaResult("NOT_DETECTED", null, emptyList(), "No se obtuvo GetCapabilities ONVIF (HTTP ${caps.code ?: "?"}).")
        }
        val mediaXaddr = parseMediaXaddr(caps.body)
            ?: return OnvifMediaResult("NOT_DETECTED", null, emptyList(), "GetCapabilities no anunció un servicio Media con XAddr.")
        val endpointHost = runCatching { URL(endpointUrl).host }.getOrNull()
        val mediaHost = runCatching { URL(mediaXaddr).host }.getOrNull()
        if (mediaXaddr.isBlank() || (!mediaHost.isNullOrBlank() && !endpointHost.isNullOrBlank() && mediaHost != endpointHost)) {
            return OnvifMediaResult("INCONCLUSIVE", null, emptyList(), "Media XAddr ($mediaXaddr) no coincide con el host del dispositivo ($endpointHost); no se consulta otro host.")
        }
        val profilesBody = """<GetProfiles xmlns="http://www.onvif.org/ver10/media/wsdl"/>"""
        val profilesResp = postSoap(mediaXaddr, profilesBody, "http://www.onvif.org/ver10/media/wsdl/GetProfiles", credentials, timeoutMs)
        if (profilesResp.code == 401 || profilesResp.code == 403) {
            return OnvifMediaResult("AUTH_REQUIRED", null, emptyList(), "GetProfiles requiere autenticación (HTTP ${profilesResp.code}).")
        }
        if (profilesResp.code != 200) {
            return OnvifMediaResult("INCONCLUSIVE", null, emptyList(), "GetProfiles no respondió correctamente (HTTP ${profilesResp.code ?: "?"}).")
        }
        val profiles = parseProfileTokens(profilesResp.body)
        if (profiles.isEmpty()) {
            return OnvifMediaResult("INCONCLUSIVE", null, emptyList(), "GetProfiles respondió sin perfiles con token reconocible.")
        }
        val token = escapeXml(profiles.first())
        val streamBody = """<GetStreamUri xmlns="http://www.onvif.org/ver10/media/wsdl"><ProfileToken>$token</ProfileToken><StreamSetup><Stream>RTP-Unicast</Stream><Transport><Protocol>RTSP</Protocol></Transport></StreamSetup></GetStreamUri>"""
        val streamResp = postSoap(mediaXaddr, streamBody, "http://www.onvif.org/ver10/media/wsdl/GetStreamUri", credentials, timeoutMs)
        if (streamResp.code == 401 || streamResp.code == 403) {
            return OnvifMediaResult("AUTH_REQUIRED", null, profiles, "GetStreamUri requiere autenticación (HTTP ${streamResp.code}).")
        }
        val uri = parseStreamUri(streamResp.body)
        return if (uri != null) {
            OnvifMediaResult("CONFIRMED", uri, profiles, "GetStreamUri confirmó una URI de vídeo RTSP para el perfil ${profiles.first()} (${profiles.size} perfil(es)).")
        } else {
            OnvifMediaResult("INCONCLUSIVE", null, profiles, "GetStreamUri no devolvió una URI rtsp:// reconocible (HTTP ${streamResp.code ?: "?"}).")
        }
    }

    fun parseMediaXaddr(capabilitiesXml: String): String? {
        val mediaBlock = Regex("<(?:[A-Za-z0-9_.-]+:)?Media(?:\\s[^>]*)?>(.*?)</(?:[A-Za-z0-9_.-]+:)?Media>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(capabilitiesXml)?.groupValues?.getOrNull(1) ?: return null
        return xmlValue(mediaBlock, "XAddr")
    }

    fun parseProfileTokens(profilesXml: String): List<String> {
        val regex = Regex("<(?:[A-Za-z0-9_.-]+:)?Profiles\\b[^>]*\\btoken=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
        return regex.findAll(profilesXml).map { it.groupValues[1] }.distinct().take(10).toList()
    }

    fun parseStreamUri(streamXml: String): String? =
        xmlValue(streamXml, "Uri")?.takeIf { it.startsWith("rtsp://", true) }

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

    fun parseDeviceInformation(xml: String): OnvifDeviceInfo = OnvifDeviceInfo(
        manufacturer = xmlValue(xml, "Manufacturer"),
        model = xmlValue(xml, "Model"),
        firmware = xmlValue(xml, "FirmwareVersion"),
        serialNumber = xmlValue(xml, "SerialNumber"),
        hardwareId = xmlValue(xml, "HardwareId")
    )

    private data class SoapResponse(
        val code: Int?,
        val body: String,
        val wwwAuthenticate: String?,
        val error: String? = null,
        val authChallenge: Boolean = false
    )

    private fun postSoap(
        endpointUrl: String,
        innerBody: String,
        action: String,
        credentials: OnvifCredentials?,
        timeoutMs: Int
    ): SoapResponse {
        val envelope = """<?xml version="1.0" encoding="UTF-8"?>
<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope">
<s:Body>$innerBody</s:Body>
</s:Envelope>"""
        var last: SoapResponse? = null
        for (contentType in listOf("application/soap+xml; charset=utf-8", "text/xml; charset=utf-8")) {
            val first = httpPost(endpointUrl, envelope, action, contentType, null, timeoutMs)
            if (first.code == 415) {
                last = first
                continue
            }
            if (first.code == 401 || first.code == 403) {
                if (credentials != null && credentials.username.isNotBlank() && first.wwwAuthenticate != null) {
                    val auth = buildAuthorization(first.wwwAuthenticate, endpointUrl, "POST", credentials)
                    if (auth != null) {
                        val retried = httpPost(endpointUrl, envelope, action, contentType, auth, timeoutMs)
                        return retried.copy(authChallenge = true)
                    }
                }
                return first.copy(authChallenge = true)
            }
            return first
        }
        return last ?: SoapResponse(null, "", null, "Sin respuesta HTTP")
    }

    private fun httpPost(
        endpointUrl: String,
        body: String,
        action: String,
        contentType: String,
        authorization: String?,
        timeoutMs: Int
    ): SoapResponse {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "POST"
                doOutput = true
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", contentType)
                setRequestProperty("SOAPAction", "\"$action\"")
                setRequestProperty("User-Agent", "CamProbe/1.0")
                if (authorization != null) setRequestProperty("Authorization", authorization)
            }
            val bytes = body.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.use { readLimited(it, 64 * 1024) }?.toString(Charsets.UTF_8).orEmpty()
            val challenge = connection.headerFields.entries
                .firstOrNull { it.key.equals("WWW-Authenticate", ignoreCase = true) }
                ?.value?.firstOrNull()
                ?: connection.getHeaderField("WWW-Authenticate")
            SoapResponse(code, responseBody, challenge)
        } catch (e: Exception) {
            SoapResponse(null, "", null, e.message?.take(160) ?: e.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
    }

    fun buildAuthorization(challenge: String, url: String, method: String, credentials: OnvifCredentials): String? {
        val trimmed = challenge.trim()
        if (trimmed.startsWith("Basic", ignoreCase = true)) {
            val token = base64Encode("${credentials.username}:${credentials.password}".toByteArray(Charsets.UTF_8))
            return "Basic $token"
        }
        if (!trimmed.startsWith("Digest", ignoreCase = true)) return null
        val params = mutableMapOf<String, String>()
        Regex("([A-Za-z0-9_-]+)\\s*=\\s*(?:\"([^\"]*)\"|([^,\\s]+))").findAll(trimmed).forEach { match ->
            val value = match.groups[2]?.value ?: match.groups[3]?.value ?: ""
            params[match.groupValues[1].lowercase(Locale.US)] = value
        }
        val realm = params["realm"] ?: return null
        val nonce = params["nonce"] ?: return null
        val qopRaw = params["qop"]
        val algorithm = params["algorithm"] ?: "MD5"
        if (!algorithm.equals("MD5", ignoreCase = true)) return null
        val parsed = URL(url)
        val uri = parsed.file.ifBlank { "/" }
        val ha1 = md5Hex("${credentials.username}:$realm:${credentials.password}")
        val ha2 = md5Hex("$method:$uri")
        val qop = qopRaw?.split(",")?.map { it.trim() }?.firstOrNull { it.equals("auth", ignoreCase = true) }
        val nc = "00000001"
        val cnonce = UUID.randomUUID().toString().replace("-", "").take(16)
        val response = if (qop != null) {
            md5Hex("$ha1:$nonce:$nc:$cnonce:$qop:$ha2")
        } else {
            md5Hex("$ha1:$nonce:$ha2")
        }
        val header = buildString {
            append("Digest username=\"").append(credentials.username.replace("\"", "")).append("\", ")
            append("realm=\"").append(realm.replace("\"", "")).append("\", ")
            append("nonce=\"").append(nonce.replace("\"", "")).append("\", ")
            append("uri=\"").append(uri).append("\", ")
            append("response=\"").append(response).append("\", ")
            append("algorithm=$algorithm")
            if (params["opaque"] != null) append(", opaque=\"").append(params["opaque"]!!.replace("\"", "")).append("\"")
            if (qop != null) append(", qop=$qop, nc=$nc, cnonce=\"$cnonce\"")
        }
        return header
    }

    /** Base64 propia para no depender de java.util.Base64 (API 26) en Android 7. */
    private fun base64Encode(bytes: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val out = StringBuilder((bytes.size + 2) / 3 * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val has1 = i + 1 < bytes.size
            val has2 = i + 2 < bytes.size
            val b1 = if (has1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (has2) bytes[i + 2].toInt() and 0xFF else 0
            out.append(alphabet[b0 shr 2])
            out.append(alphabet[((b0 and 0x03) shl 4) or (b1 shr 4)])
            out.append(if (has1) alphabet[((b1 and 0x0F) shl 2) or (b2 shr 6)] else '=')
            out.append(if (has2) alphabet[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    private fun md5Hex(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun containsElement(xml: String, tag: String): Boolean =
        Regex("<(?:[A-Za-z0-9_.-]+:)?$tag(?:\\s|>|/)").containsMatchIn(xml)

    private fun firstTagValue(xml: String, tag: String): String? = xmlValue(xml, tag)

    private fun xmlValue(xml: String, tag: String): String? {
        val regex = Regex(
            "<(?:[A-Za-z0-9_.-]+:)?$tag(?:\\s[^>]*)?>(.*?)</(?:[A-Za-z0-9_.-]+:)?$tag>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val raw = regex.find(xml)?.groupValues?.getOrNull(1) ?: return null
        val cleaned = raw.replace(Regex("<!\\[CDATA\\[(.*?)]]>", RegexOption.DOT_MATCHES_ALL)) { it.groupValues[1] }
            .replace(Regex("<[^>]+>"), " ")
            .let(::decodeXmlEntities)
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(160).ifBlank { null }
    }

    private fun decodeXmlEntities(value: String): String = value
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    private fun readLimited(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (out.size() < maxBytes) {
            val read = input.read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
