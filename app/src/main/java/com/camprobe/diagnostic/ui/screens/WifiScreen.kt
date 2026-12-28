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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.camprobe.diagnostic.data.local.WifiSnapshotEntity
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.StatusTone
import com.camprobe.diagnostic.util.Formatters

@Composable
fun WifiScreen(vm: CamProbeViewModel) {
    val snapshots by vm.wifiSnapshots.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    var note by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "Wi-Fi y aprovisionamiento", icon = Icons.Default.WifiFind) {
                Text(
                    "Registra la red del teléfono y las redes visibles antes, durante y después de configurar la cámara. Un SSID con patrón CAM_/IPC/Yi se marca como posible punto de acceso de cámara, nunca como confirmado. No se recopilan contraseñas Wi-Fi ni se conecta a redes ajenas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("Nota del momento (ej. antes de configurar, cámara en modo AP)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { vm.captureWifiSnapshot(note) }, enabled = !scan.isBusy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (scan.wifiScanning) "Escaneando Wi-Fi…" else "Escanear y registrar estado Wi-Fi")
                }
                if (scan.wifiScanning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Limitaciones Android: el escaneo puede devolver resultados en caché y requiere ubicación activa en muchas versiones; Android 10+ limita la frecuencia de startScan. En Android 13+ el SSID puede ocultarse sin permiso de ubicación.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (snapshots.isEmpty()) {
            item {
                SectionCard(title = "Instantáneas Wi-Fi (0)", icon = Icons.Default.WifiFind) {
                    Text("Aún no hay instantáneas Wi-Fi en esta sesión.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            item { Text("Instantáneas Wi-Fi (${snapshots.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
            items(snapshots, key = { it.id }) { w -> WifiCard(w) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun WifiCard(w: WifiSnapshotEntity) {
    val networks = remember(w.networksJson) { runCatching { kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<List<com.camprobe.diagnostic.scanner.WifiNetworkInfo>>(w.networksJson) }.getOrDefault(emptyList()) }
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(w.ssid ?: "SSID no disponible", style = MaterialTheme.typography.titleMedium)
                    Text(Formatters.timestamp(w.capturedAt) + (if (w.note.isNotBlank()) " · ${w.note}" else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(if (w.internetAvailable) "Internet validado" else "Sin internet validado", if (w.internetAvailable) StatusTone.INFO else StatusTone.WARN)
            }
            Spacer(Modifier.height(6.dp))
            Text("IP: ${w.ipAddress ?: "—"} · Gateway: ${w.gateway ?: "—"} · Subred: ${w.subnet ?: "—"}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("Banda: ${com.camprobe.diagnostic.scanner.WifiAnalyzer.bandForFrequency(w.frequencyMhz)} · RSSI: ${w.rssi ?: "—"} dBm · Enlace: ${w.linkSpeedMbps ?: "—"} Mbps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (networks.any { it.possibleCameraAp }) {
                Spacer(Modifier.height(6.dp))
                Text("Posible AP de cámara por nombre: ${networks.filter { it.possibleCameraAp }.joinToString(", ") { it.ssid }} (indicio, no confirmado)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            }
            if (networks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                networks.take(12).forEach { n ->
                    Text("• ${n.ssid} · ${n.band} · ${n.security} · ${n.rssi} dBm" + if (n.possibleCameraAp) " · posible AP cámara" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (networks.size > 12) Text("… y ${networks.size - 12} red(es) más", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
