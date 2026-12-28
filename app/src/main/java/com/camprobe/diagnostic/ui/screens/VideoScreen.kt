package com.camprobe.diagnostic.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camprobe.diagnostic.data.local.DeviceEntity
import com.camprobe.diagnostic.data.local.VideoAnalysisEntity
import com.camprobe.diagnostic.domain.model.OnvifCredentials
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.AnalyzeDialog
import com.camprobe.diagnostic.ui.components.DropdownSelector
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.StatusTone
import com.camprobe.diagnostic.util.Formatters

@Composable
fun VideoScreen(vm: CamProbeViewModel) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    val selected by vm.selectedDevice.collectAsStateWithLifecycle()
    val analyses by vm.videoAnalyses.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val eligible = devices.filter { !it.localIp.isNullOrBlank() }
    var videoDeviceId by remember { mutableStateOf<Long?>(null) }
    var showCreds by remember { mutableStateOf(false) }
    if (videoDeviceId == null || eligible.none { it.id == videoDeviceId }) {
        videoDeviceId = selected?.id?.takeIf { id -> eligible.any { it.id == id } } ?: eligible.firstOrNull()?.id
    }
    val device = eligible.firstOrNull { it.id == videoDeviceId }
    val deviceAnalyses = analyses.filter { it.deviceId == videoDeviceId }.sortedByDescending { it.timestamp }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "Video Protocol Analyzer", icon = Icons.Default.CameraAlt) {
                Text(
                    "Comprueba RTSP/SDP, ONVIF Media (GetProfiles/GetStreamUri), HLS (#EXTM3U), HTTP vídeo, indicios WebRTC y puertos P2P. No descarga ni reproduce el vídeo completo; un puerto abierto no confirma vídeo.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                if (eligible.isEmpty()) {
                    Text("No hay dispositivos con IP local. Escanea la red y analiza primero.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                } else {
                    DropdownSelector(
                        label = "Dispositivo", current = device?.let { "${it.friendlyName} · ${it.localIp}" } ?: "Selecciona…",
                        options = eligible.map { it.id.toString() to "${it.friendlyName} · ${it.localIp}" },
                        onSelect = { videoDeviceId = it.toLongOrNull() }, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showCreds = true },
                        enabled = !scan.isBusy && device != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (scan.videoDeviceId != null) "Analizando vídeo…" else "Analizar protocolos de vídeo") }
                    if (scan.videoDeviceId != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(scan.videoProgress?.step ?: "Analizando…", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(4.dp))
                        val frac = scan.videoProgress?.fraction
                        if (frac != null) LinearProgressIndicator(progress = { frac.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Credenciales ONVIF opcionales: solo se usan en memoria para GetProfiles/GetStreamUri; no se guardan ni se exportan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (deviceAnalyses.isEmpty()) {
            item {
                SectionCard(title = "Análisis de vídeo (0)", icon = Icons.Default.CameraAlt) {
                    Text("Sin análisis de vídeo para este dispositivo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            item { Text("Análisis de vídeo (${deviceAnalyses.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
            items(deviceAnalyses, key = { it.id }) { a -> VideoCard(a) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
    if (showCreds) {
        val target = device
        AnalyzeDialog(
            deviceName = target?.friendlyName ?: "dispositivo",
            onDismiss = { showCreds = false },
            onConfirm = { creds: OnvifCredentials? ->
                showCreds = false
                if (target != null) vm.analyzeVideo(target.id, creds)
            }
        )
    }
}

@Composable
private fun VideoCard(v: VideoAnalysisEntity) {
    val tone = when (v.verdict) {
        "LOCAL_VIDEO_CONFIRMED" -> StatusTone.OK
        "AUTH_REQUIRED", "LOCAL_VIDEO_PROBABLE" -> StatusTone.WARN
        else -> StatusTone.NEUTRAL
    }
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Veredicto: ${v.verdict}", style = MaterialTheme.typography.titleMedium)
                    Text(Formatters.timestamp(v.timestamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    when (v.verdict) {
                        "LOCAL_VIDEO_CONFIRMED" -> "Vídeo local confirmado"
                        "LOCAL_VIDEO_PROBABLE" -> "Probable"
                        "AUTH_REQUIRED" -> "Requiere autenticación"
                        else -> "Indeterminado"
                    }, tone
                )
            }
            Spacer(Modifier.height(8.dp))
            ProtocolVideoRow("RTSP", v.rtspStatus, v.rtspUrl)
            ProtocolVideoRow("ONVIF Media", v.onvifMediaStatus, v.onvifStreamUri)
            ProtocolVideoRow("HLS", v.hlsStatus, v.hlsUrl)
            ProtocolVideoRow("HTTP vídeo", v.httpVideoStatus, null)
            ProtocolVideoRow("WebRTC", v.webrtcStatus, null)
            ProtocolVideoRow("P2P", v.p2pStatus, null)
            if (v.sdpVideoCodecs.isNotBlank() || v.sdpAudioCodecs.isNotBlank() || v.resolution != null) {
                Spacer(Modifier.height(4.dp))
                Text("SDP: vídeo=${v.sdpVideoCodecs.ifBlank { "—" }} · audio=${v.sdpAudioCodecs.ifBlank { "—" }} · resolución=${v.resolution ?: "—"}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            if (v.hlsResolution != null || v.hlsCodecs != null) {
                Text("HLS: resolución=${v.hlsResolution ?: "—"} · códecs=${v.hlsCodecs ?: "—"}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(6.dp))
            Text(v.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProtocolVideoRow(label: String, status: String, endpoint: String?) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Text(label, modifier = Modifier.width(92.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(modifier = Modifier.weight(1f)) {
            StatusPill(videoLabel(status), videoTone(status))
            if (!endpoint.isNullOrBlank()) Text(endpoint, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun videoLabel(s: String): String = when (s) {
    "CONFIRMED" -> "Confirmado"; "PROBABLE" -> "Probable"; "AUTH_REQUIRED" -> "Requiere autenticación"
    "INCONCLUSIVE" -> "Inconcluso"; "INDETERMINATE" -> "Indeterminado"; "NOT_DETECTED" -> "No detectado"; "NOT_TESTED" -> "No probado"
    else -> s
}

private fun videoTone(s: String): StatusTone = when (s) {
    "CONFIRMED" -> StatusTone.OK; "PROBABLE" -> StatusTone.INFO; "AUTH_REQUIRED", "INCONCLUSIVE", "INDETERMINATE" -> StatusTone.WARN; else -> StatusTone.NEUTRAL
}
