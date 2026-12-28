package com.camprobe.diagnostic.report

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class ExportPayload(
    val filename: String,
    val mime: String,
    val displayName: String,
    val bytes: ByteArray
) {
    val content: String get() = bytes.toString(Charsets.UTF_8)
}

object ReportExporter {
    const val MIME_JSON = "application/json"
    const val MIME_HTML = "text/html"
    const val MIME_TXT = "text/plain"
    const val MIME_PDF = "application/pdf"

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun json(report: DiagnosticReport): String = json.encodeToString(report)

    fun html(report: DiagnosticReport): String = ReportHtml.render(report)

    fun txt(report: DiagnosticReport): String = ReportText.render(report)

    fun jsonPayload(report: DiagnosticReport): ExportPayload =
        payload(report, "json", MIME_JSON, "Informe JSON", json(report).toByteArray(Charsets.UTF_8))

    fun htmlPayload(report: DiagnosticReport): ExportPayload =
        payload(report, "html", MIME_HTML, "Informe HTML", html(report).toByteArray(Charsets.UTF_8))

    fun txtPayload(report: DiagnosticReport): ExportPayload =
        payload(report, "txt", MIME_TXT, "Informe TXT", txt(report).toByteArray(Charsets.UTF_8))

    fun pdfPayload(report: DiagnosticReport): ExportPayload =
        payload(report, "pdf", MIME_PDF, "Informe PDF", ReportPdf.render(report))

    private fun payload(report: DiagnosticReport, ext: String, mime: String, displayName: String, bytes: ByteArray): ExportPayload {
        val base = "CamProbe_${safe(report.device?.name ?: report.session.name)}_${fileStamp(report.generated_at_epoch_ms)}"
        return ExportPayload("$base.$ext", mime, displayName, bytes)
    }

    suspend fun writeToUri(context: Context, uri: Uri, payload: ExportPayload) {
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw IllegalStateException("No se pudo abrir el destino seleccionado.")
            stream.use { it.write(payload.bytes) }
        }
    }

    suspend fun writeToUri(context: Context, uri: Uri, content: String) {
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw IllegalStateException("No se pudo abrir el destino seleccionado.")
            stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
        }
    }

    fun share(context: Context, payload: ExportPayload): Boolean {
        return try {
            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
            val file = File(dir, payload.filename)
            file.writeBytes(payload.bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = payload.mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Informe CamProbe")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Compartir informe CamProbe").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun safe(value: String): String = value.trim().replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_', '.').ifBlank { "sesion" }.take(40)

    private fun fileStamp(epochMs: Long): String {
        val format = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
        return format.format(java.util.Date(epochMs))
    }
}
