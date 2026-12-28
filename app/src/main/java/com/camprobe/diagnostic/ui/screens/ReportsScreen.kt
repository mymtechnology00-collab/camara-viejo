package com.camprobe.diagnostic.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camprobe.diagnostic.data.local.DeviceEntity
import com.camprobe.diagnostic.domain.model.FindingStatus
import com.camprobe.diagnostic.report.ExportPayload
import com.camprobe.diagnostic.report.ReportExporter
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.DropdownSelector
import com.camprobe.diagnostic.ui.components.InfoRow
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.confidenceLabel
import com.camprobe.diagnostic.ui.components.deviceTypeLabel
import com.camprobe.diagnostic.ui.components.findingStatusLabel
import com.camprobe.diagnostic.ui.components.toneForFinding
import com.camprobe.diagnostic.util.Formatters
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun ReportsScreen(vm: CamProbeViewModel, initialSessionId: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val activeSessionId by vm.activeSessionId.collectAsStateWithLifecycle()
    val selectedDeviceId by vm.selectedDeviceId.collectAsStateWithLifecycle()

    var selectedSessionId by rememberSaveable { mutableStateOf(if (initialSessionId > 0L) initialSessionId else 0L) }
    var reportDeviceId by remember { mutableStateOf<Long?>(null) }
    var deviceChoiceTouched by remember(selectedSessionId) { mutableStateOf(false) }
    var pendingSessionId by rememberSaveable { mutableStateOf(-1L) }
    var pendingDeviceId by rememberSaveable { mutableStateOf(-1L) }
    var working by remember { mutableStateOf(false) }

    LaunchedEffect(initialSessionId, activeSessionId, sessions) {
        if (initialSessionId > 0L && selectedSessionId != initialSessionId) {
            selectedSessionId = initialSessionId
        } else if (selectedSessionId <= 0L || sessions.none { it.id == selectedSessionId }) {
            selectedSessionId = activeSessionId ?: sessions.firstOrNull()?.id ?: 0L
        }
    }
    val sid = selectedSessionId

    val sessionFlow = remember(sid) { if (sid > 0L) vm.sessionFlow(sid) else flowOf(null) }
    val session by sessionFlow.collectAsStateWithLifecycle(initialValue = null)
    val devicesFlow = remember(sid) { if (sid > 0L) vm.devicesForSession(sid) else flowOf(emptyList()) }
    val devices by devicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val findingsFlow = remember(sid) { if (sid > 0L) vm.findingsForSession(sid) else flowOf(emptyList()) }
    val findings by findingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val portsFlow = remember(sid) { if (sid > 0L) vm.portsForSession(sid) else flowOf(emptyList()) }
    val ports by portsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val snapshotsFlow = remember(sid) { if (sid > 0L) vm.cloudForSession(sid) else flowOf(emptyList()) }
    val snapshots by snapshotsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(devices, selectedDeviceId, sid) {
        val current = reportDeviceId
        if (!deviceChoiceTouched) {
            val candidate = selectedDeviceId?.takeIf { id -> devices.any { it.id == id } } ?: devices.firstOrNull()?.id
            if (candidate != current) reportDeviceId = candidate
        } else if (current != null && devices.none { it.id == current }) {
            reportDeviceId = devices.firstOrNull()?.id
        }
    }
    val reportDevice = devices.firstOrNull { it.id == reportDeviceId }

    fun payloadFor(format: String, report: com.camprobe.diagnostic.report.DiagnosticReport): ExportPayload = when (format) {
        "html" -> ReportExporter.htmlPayload(report)
        "txt" -> ReportExporter.txtPayload(report)
        "pdf" -> ReportExporter.pdfPayload(report)
        else -> ReportExporter.jsonPayload(report)
    }

    fun deliverExport(uri: Uri?, format: String) {
        val pendingSid = pendingSessionId
        val pendingDev = pendingDeviceId.takeIf { it >= 0L }
        pendingSessionId = -1L
        pendingDeviceId = -1L
        if (uri != null && pendingSid > 0L) {
            scope.launch {
                val result = vm.buildReport(pendingSid, pendingDev)
                result.onSuccess { report ->
                    val payload = payloadFor(format, report)
                    try {
                        ReportExporter.writeToUri(context, uri, payload)
                        vm.postMessage("Informe ${format.uppercase()} guardado en el destino elegido.")
                    } catch (e: Exception) {
                        vm.postMessage("No se pudo guardar el informe: ${e.message ?: "error"}")
                    }
                }.onFailure { e ->
                    vm.postMessage("No se pudo regenerar el informe: ${e.message ?: "error"}")
                }
            }
        }
    }

    val jsonSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ReportExporter.MIME_JSON)) { uri -> deliverExport(uri, "json") }
    val htmlSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ReportExporter.MIME_HTML)) { uri -> deliverExport(uri, "html") }
    val txtSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ReportExporter.MIME_TXT)) { uri -> deliverExport(uri, "txt") }
    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ReportExporter.MIME_PDF)) { uri -> deliverExport(uri, "pdf") }

    val exportReport: (String) -> Unit = { format ->
        if (sid <= 0L || working) {
            vm.postMessage("Selecciona una sesión con datos.")
        } else {
            scope.launch {
                working = true
                val result = vm.buildReport(sid, reportDeviceId)
                result.onSuccess { report ->
                    val payload = payloadFor(format, report)
                    pendingSessionId = sid
                    pendingDeviceId = reportDeviceId ?: -1L
                    when (format) {
                        "html" -> htmlSaver.launch(payload.filename)
                        "txt" -> txtSaver.launch(payload.filename)
                        "pdf" -> pdfSaver.launch(payload.filename)
                        else -> jsonSaver.launch(payload.filename)
                    }
                }.onFailure { e ->
                    vm.postMessage("No se pudo generar el informe: ${e.message ?: "error"}")
                }
                working = false
            }
        }
    }
    val shareReport: (Boolean) -> Unit = { asHtml ->
        if (sid <= 0L || working) {
            vm.postMessage("Selecciona una sesión con datos.")
        } else {
            scope.launch {
                working = true
                val result = vm.buildReport(sid, reportDeviceId)
                result.onSuccess { report ->
                    val payload = if (asHtml) ReportExporter.htmlPayload(report) else ReportExporter.jsonPayload(report)
                    if (ReportExporter.share(context, payload)) {
                        vm.postMessage("Informe preparado para compartir.")
                    } else {
                        vm.postMessage("No se pudo abrir el menú para compartir.")
                    }
                }.onFailure { e ->
                    vm.postMessage("No se pudo generar el informe: ${e.message ?: "error"}")
                }
                working = false
            }
        }
    }

    val sessionOptions = sessions.map { it.id.toString() to "${it.name} · ${Formatters.shortTimestamp(it.startedAt)}" }
    val deviceOptions = listOf("" to "Sin dispositivo (resumen de sesión)") + devices.map {
        it.id.toString() to "${it.friendlyName} · ${it.localIp ?: it.bluetoothId ?: "sin IP"}"
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "Fuente del informe", icon = Icons.Default.Description) {
                if (sessions.isEmpty()) {
                    Text("Aún no hay sesiones. Ejecuta un escaneo para crear una.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    DropdownSelector(
                        label = "Sesión",
                        current = session?.let { "${it.name} · ${Formatters.shortTimestamp(it.startedAt)}" } ?: "Selecciona…",
                        options = sessionOptions,
                        onSelect = {
                            selectedSessionId = it.toLongOrNull() ?: 0L
                            reportDeviceId = null
                            deviceChoiceTouched = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector(
                        label = "Dispositivo del informe",
                        current = reportDevice?.let { "${it.friendlyName} · ${it.localIp ?: it.bluetoothId ?: "sin IP"}" } ?: "Sin dispositivo (resumen de sesión)",
                        options = deviceOptions,
                        onSelect = {
                            deviceChoiceTouched = true
                            reportDeviceId = it.toLongOrNull()
                        },
                        enabled = devices.isNotEmpty() || reportDeviceId != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(10.dp))
                val currentSession = session
                if (currentSession != null) {
                    InfoRow("Sesión", currentSession.name)
                    InfoRow("Inicio", Formatters.timestamp(currentSession.startedAt))
                    InfoRow("Cierre", currentSession.finishedAt?.let { Formatters.timestamp(it) } ?: "En curso")
                    InfoRow("Wi-Fi", currentSession.wifiSsid)
                    InfoRow("IP / subred", listOfNotNull(currentSession.phoneIp, currentSession.subnet).joinToString(" · ").ifBlank { null })
                    if (!currentSession.summary.isNullOrBlank()) InfoRow("Resumen", currentSession.summary)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Dispositivos: ${devices.size} · Hallazgos confirmados: ${findings.count { it.status == FindingStatus.CONFIRMED.name }} · Puertos abiertos: ${ports.count { it.transport == "TCP" && it.state == "OPEN" }} · Instantáneas de nube: ${snapshots.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (reportDevice != null) {
            item {
                SectionCard(title = "Dispositivo seleccionado para el informe", icon = Icons.Default.Description) {
                    Text(reportDevice.friendlyName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${deviceTypeLabel(reportDevice.deviceType)} · ${reportDevice.localIp ?: "sin IP"} · ${confidenceLabel(reportDevice.confidence)} (${reportDevice.confidenceScore}/100)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("RTSP", "ONVIF", "HTTP", "HTTPS").forEach { proto ->
                            val f = findings.firstOrNull { it.deviceId == reportDevice.id && it.protocol == proto }
                            StatusPill(
                                "$proto: ${findingStatusLabel(f?.status ?: "NOT_TESTED")}",
                                toneForFinding(f?.status ?: "NOT_TESTED")
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "Exportar y compartir", icon = Icons.Default.Download) {
                Text(
                    "El informe JSON contiene todos los campos estructurados; TXT es texto plano; HTML es legible e imprimible; PDF se genera localmente con PdfDocument. Nada se sube automáticamente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                if (working) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { exportReport("json") }, enabled = sid > 0L && !working, modifier = Modifier.weight(1f)) { Text("JSON") }
                    Button(onClick = { exportReport("txt") }, enabled = sid > 0L && !working, modifier = Modifier.weight(1f)) { Text("TXT") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { exportReport("html") }, enabled = sid > 0L && !working, modifier = Modifier.weight(1f)) { Text("HTML") }
                    Button(onClick = { exportReport("pdf") }, enabled = sid > 0L && !working, modifier = Modifier.weight(1f)) { Text("PDF") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { shareReport(false) }, enabled = sid > 0L && !working, modifier = Modifier.weight(1f)) {
                        androidx.compose.material3.Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Compartir JSON")
                    }
                    OutlinedButton(onClick = { shareReport(true) }, enabled = sid > 0L && !working, modifier = Modifier.weight(1f)) {
                        androidx.compose.material3.Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Compartir HTML")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "También puedes elegir Compartir para enviar el JSON o el HTML a otra aplicación.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}
