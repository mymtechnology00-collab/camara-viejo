package com.camprobe.diagnostic.scanner

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import java.security.MessageDigest

@Serializable
data class QrField(
    val key: String,
    val value: String,
    val category: String,
    val sensitive: Boolean = false
)

data class QrAnalysisResult(
    val format: String,
    val rawRedacted: String,
    val fields: List<QrField>,
    val identifiers: List<String>,
    val model: String?,
    val manufacturer: String?,
    val confidence: String,
    val sha256: String,
    val rawLength: Int,
    val fieldsJson: String,
    val identifiersJson: String
)

object QrAnalyzer {
    private val json = Json { encodeDefaults = true }
    private val sensitiveKeyParts = listOf("pass", "pwd", "secret", "token", "credential", "private", "apikey", "api_key", "auth", "key", "psk", "signature", "cookie", "session")
    private val identifierKeyParts = listOf("device_id", "deviceid", "devid", "did", "serial", "sn", "uuid", "uid", "imei", "mac", "barcode", "qr_id", "product_id", "pid", "model_id")
    private val configKeyParts = listOf("ssid", "wifi", "network", "url", "server", "host", "region", "timezone", "lang", "channel", "firmware", "version", "ver", "type", "protocol", "port")
    private val modelKeys = listOf("model", "product", "device_model", "product_model", "device_type")
    private val manufacturerKeys = listOf("manufacturer", "brand", "vendor", "maker", "company", "oem")
    private val macRegex = Regex("(?i)\\b([0-9a-f]{2}[:-]){5}[0-9a-f]{2}\\b")
    private val uuidRegex = Regex("(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b")
    private val idRegex = Regex("\\b[A-Za-z0-9][A-Za-z0-9_-]{7,40}\\b")
    private val kvRegex = Regex("([A-Za-z0-9_.-]{2,32})\\s*[:=]\\s*([^;\\n,]{1,160})")

    fun isSensitiveKey(key: String): Boolean {
        val lower = key.lowercase()
        return sensitiveKeyParts.any { lower.contains(it) }
    }

    fun redactValue(key: String, value: String): String {
        if (isSensitiveKey(key)) return if (value.isBlank()) "" else "***REDACTADO***"
        val trimmed = value.trim()
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return sanitizeUrl(trimmed)
        return trimmed.take(300)
    }

    fun sanitizeUrl(url: String): String {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme ?: ""
            val host = uri.host ?: ""
            val port = if (uri.port > 0) ":${uri.port}" else ""
            val path = uri.rawPath?.take(160) ?: ""
            val query = uri.rawQuery?.split("&")?.joinToString("&") { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) pair else {
                    val k = pair.substring(0, idx)
                    if (isSensitiveKey(k)) "$k=***REDACTADO***" else "$k=${pair.substring(idx + 1).take(80)}"
                }
            } ?: ""
            val queryPart = if (query.isBlank()) "" else "?$query"
            if (host.isBlank()) "$scheme:$path$queryPart".take(400) else "$scheme://$host$port$path$queryPart"
        } catch (_: Exception) {
            "***URL no válida o redactada***"
        }
    }

    fun analyze(rawInput: String): QrAnalysisResult {
        val raw = rawInput.trim()
        val sha = sha256(raw)
        val fields = mutableListOf<QrField>()
        val identifiers = LinkedHashSet<String>()
        var format = "text"
        var rawRedacted = sanitizePlainText(raw)
        var model: String? = null
        var manufacturer: String? = null

        when {
            raw.startsWith("WIFI:", true) -> {
                format = "wifi_qr"
                val parsed = parseWifiQr(raw)
                parsed.forEach { (k, v) -> fields.add(QrField(k, if (k.equals("P", true)) "***REDACTADO***" else v, if (k.equals("P", true)) "credencial" else "red", k.equals("P", true))) }
                rawRedacted = parsed.joinToString("; ") { (k, v) ->
                    "$k:${if (k.equals("P", true)) "***REDACTADO***" else v}"
                }.take(400)
                parsed.firstOrNull { it.first.equals("S", true) }?.second?.takeIf { it.isNotBlank() }?.let { identifiers.add(it.take(80)) }
            }
            raw.startsWith("{") || raw.startsWith("[") -> {
                format = "json"
                val element = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
                if (element != null) {
                    flattenJson(element, "", fields, 0)
                    rawRedacted = fields.joinToString("; ") { "${it.key}=${it.value}" }.take(500)
                } else {
                    rawRedacted = sanitizePlainText(raw)
                }
            }
            raw.startsWith("http://", true) || raw.startsWith("https://", true) -> {
                format = "url"
                rawRedacted = sanitizeUrl(raw)
                val uri = runCatching { URI(raw) }.getOrNull()
                if (uri != null) {
                    fields.add(QrField("scheme", uri.scheme ?: "", "configuracion"))
                    fields.add(QrField("host", uri.host ?: "", "configuracion"))
                    uri.rawPath?.takeIf { it.length > 1 }?.let { fields.add(QrField("path", it.take(200), "configuracion")) }
                    uri.rawQuery?.split("&")?.forEach { pair ->
                        val idx = pair.indexOf('=')
                        if (idx > 0) {
                            val k = java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                            val v = java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                            fields.add(QrField(k, redactValue(k, v), categoryFor(k), isSensitiveKey(k)))
                        }
                    }
                    uuidRegex.find(raw)?.value?.let { identifiers.add(it) }
                    macRegex.find(raw)?.value?.let { identifiers.add(it.uppercase()) }
                }
            }
            else -> {
                val matches = kvRegex.findAll(raw).toList()
                if (matches.isNotEmpty()) {
                    format = "key_value"
                    matches.take(40).forEach { m ->
                        val k = m.groupValues[1]
                        val v = m.groupValues[2]
                        fields.add(QrField(k, redactValue(k, v), categoryFor(k), isSensitiveKey(k)))
                    }
                    rawRedacted = fields.joinToString("; ") { "${it.key}=${it.value}" }.take(500)
                }
            }
        }

        // Extraer identificadores y modelo/fabricante de los campos (siempre redactados).
        fields.forEach { field ->
            val keyLower = field.key.lowercase()
            if (isSensitiveKey(field.key)) return@forEach
            if (identifierKeyParts.any { keyLower.contains(it) }) {
                field.value.takeIf { it.isNotBlank() && it != "***REDACTADO***" && it.length >= 4 }?.let { identifiers.add(it.take(120)) }
            }
            if (model == null && modelKeys.any { keyLower == it || keyLower.endsWith(".$it") || keyLower.endsWith("_$it") }) {
                model = field.value.takeIf { it.isNotBlank() && it != "***REDACTADO***" }?.take(80)
            }
            if (manufacturer == null && manufacturerKeys.any { keyLower == it || keyLower.endsWith(".$it") || keyLower.endsWith("_$it") }) {
                manufacturer = field.value.takeIf { it.isNotBlank() && it != "***REDACTADO***" }?.take(80)
            }
            if (!field.sensitive) {
                macRegex.find(field.value)?.value?.let { identifiers.add(it.uppercase()) }
                uuidRegex.find(field.value)?.value?.let { identifiers.add(it) }
            }
        }
        if (identifiers.isEmpty()) {
            macRegex.find(raw)?.value?.let { identifiers.add(it.uppercase()) }
            uuidRegex.find(raw)?.value?.let { identifiers.add(it) }
            if (format == "text") {
                idRegex.findAll(raw).map { it.value }.filter { it.any(Char::isDigit) && it.any(Char::isLetter) }.take(3).forEach { identifiers.add(it) }
            }
        }
        val safeIdentifiers = identifiers.map { it.take(120) }.distinct().take(10)
        val confidence = when {
            format == "json" && safeIdentifiers.isNotEmpty() && (model != null || fields.size >= 3) -> "HIGH"
            format == "wifi_qr" && fields.size >= 2 -> "MEDIUM"
            format == "url" && safeIdentifiers.isNotEmpty() -> "MEDIUM"
            format == "key_value" && (safeIdentifiers.isNotEmpty() || model != null) -> "MEDIUM"
            safeIdentifiers.isNotEmpty() -> "MEDIUM"
            else -> "LOW"
        }
        return QrAnalysisResult(
            format = format,
            rawRedacted = rawRedacted,
            fields = fields.take(80),
            identifiers = safeIdentifiers,
            model = model,
            manufacturer = manufacturer,
            confidence = confidence,
            sha256 = sha,
            rawLength = raw.length,
            fieldsJson = json.encodeToString(fields.take(80)),
            identifiersJson = json.encodeToString(safeIdentifiers)
        )
    }

    private fun flattenJson(element: JsonElement, prefix: String, out: MutableList<QrField>, depth: Int) {
        if (out.size >= 80 || depth > 4) return
        when (element) {
            is JsonObject -> element.entries.forEach { (k, v) ->
                val key = if (prefix.isEmpty()) k else "$prefix.$k"
                if (v is JsonObject || v is JsonArray) flattenJson(v, key, out, depth + 1)
                else {
                    val rawValue = (v as? JsonPrimitive)?.content ?: v.toString()
                    out.add(QrField(key.take(80), redactValue(k, rawValue), categoryFor(k), isSensitiveKey(k)))
                }
            }
            is JsonArray -> element.forEachIndexed { i, v ->
                if (v is JsonObject || v is JsonArray) flattenJson(v, "$prefix[$i]", out, depth + 1)
                else {
                    val rawValue = (v as? JsonPrimitive)?.content ?: v.toString()
                    out.add(QrField("$prefix[$i]".take(80), redactValue(prefix, rawValue), categoryFor(prefix), isSensitiveKey(prefix)))
                }
            }
            is JsonPrimitive -> out.add(QrField(prefix.ifBlank { "value" }, redactValue(prefix, element.content), categoryFor(prefix), isSensitiveKey(prefix)))
        }
    }

    private fun parseWifiQr(raw: String): List<Pair<String, String>> {
        val body = raw.removePrefix("WIFI:").trimEnd(';')
        val result = mutableListOf<Pair<String, String>>()
        val regex = Regex("([A-Za-z]):((?:\\\\.|[^\\\\;])*);?")
        regex.findAll(body).forEach { match ->
            val key = match.groupValues[1]
            val value = match.groupValues[2].replace("\\;", ";").replace("\\,", ",").replace("\\:", ":").replace("\\\\", "\\")
            result.add(key to value.take(200))
        }
        return result
    }

    private fun categoryFor(key: String): String {
        val lower = key.lowercase()
        return when {
            isSensitiveKey(key) -> "credencial"
            identifierKeyParts.any { lower.contains(it) } -> "identificador"
            modelKeys.any { lower == it || lower.endsWith(".$it") || lower.endsWith("_$it") } -> "modelo"
            manufacturerKeys.any { lower == it || lower.endsWith(".$it") || lower.endsWith("_$it") } -> "fabricante"
            configKeyParts.any { lower.contains(it) } -> "configuracion"
            else -> "otro"
        }
    }

    private fun sanitizePlainText(raw: String): String {
        var text = raw.replace(Regex("(?i)(password|passwd|pwd|token|secret|api[_-]?key|private[_-]?key|auth)\\s*[:=]\\s*([^\\s;,]+)"), "$1=***REDACTADO***")
        text = text.replace(Regex("(?i)(https?://)[^/@\\s]+@"), "$1***@")
        return text.replace(Regex("\\s+"), " ").trim().take(500)
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
