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
import androidx.compose.material.icons.filled.Compare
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camprobe.diagnostic.data.local.ComparisonEntity
import com.camprobe.diagnostic.scanner.ComparisonSignal
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.DropdownSelector
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.StatusTone
import com.camprobe.diagnostic.util.Formatters
import kotlinx.serialization.json.Json

@Composable
fun CompareScreen(vm: CamProbeViewModel) {
    val devices by vm.allDevices.collectAsStateWithLifecycle()
    val comparisons by vm.comparisons.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    var idA by remember { mutableStateOf<Long?>(null) }
    var idB by remember { mutableStateOf<Long?>(null) }
    if (idA == null || devices.none { it.id == idA }) idA = devices.getOrNull(0)?.id
    if (idB == null || devices.none { it.id == idB }) idB = devices.getOrNull(1)?.id ?: devices.getOrNull(0)?.id
    val options = devices.map { it.id.toString() to "${it.friendlyName} · ${it.localIp ?: it.bluetoothId ?: "sin IP"}" }
    val nameMap = devices.associate { it.id to it.friendlyName }

    LazyColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(title = "Comparación de dispositivos", icon = Icons.Default.Compare) {
                Text(
                    "Compara QR, fabricante/modelo, servicios GATT, protocolos y puertos. El mismo nombre BLE por sí solo no demuestra que dos cámaras sean idénticas; se exigen al menos dos señales independientes fuertes para sugerir la misma familia.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                if (devices.size < 2) {
                    Text("Se necesitan al menos dos dispositivos registrados en cualquier sesión.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                } else {
                    DropdownSelector("Dispositivo A", devices.firstOrNull { it.id == idA }?.friendlyName ?: "Selecciona…", options, { idA = it.toLongOrNull() }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector("Dispositivo B", devices.firstOrNull { it.id == idB }?.friendlyName ?: "Selecciona…", options, { idB = it.toLongOrNull() }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { if (idA != null && idB != null) vm.compareDevices(idA!!, idB!!) },
                        enabled = !scan.isBusy && idA != null && idB != null, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (scan.comparing) "Comparando…" else "Comparar dispositivos") }
                    if (scan.comparing) { Spacer(Modifier.height(8.dp)); LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                }
            }
        }
        if (comparisons.isEmpty()) {
            item { SectionCard(title = "Comparaciones (0)", icon = Icons.Default.Compare) { Text("Aún no hay comparaciones guardadas en esta sesión.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        } else {
            item { Text("Comparaciones (${comparisons.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
            items(comparisons, key = { it.id }) { c -> ComparisonCard(c, nameMap) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ComparisonCard(c: ComparisonEntity, names: Map<Long, String>) {
    val signals = remember(c.signalsJson) { runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<List<ComparisonSignal>>(c.signalsJson) }.getOrDefault(emptyList()) }
    val tone = when (c.verdict) {
        "SAME_FAMILY_PROBABLE" -> StatusTone.INFO
        "SAME_PROFILE" -> StatusTone.OK
        "DIFFERENT_PROFILE" -> StatusTone.NEUTRAL
        else -> StatusTone.WARN
    }
    val label = when (c.verdict) {
        "SAME_PROFILE" -> "Mismo perfil"
        "SAME_FAMILY_PROBABLE" -> "Misma familia: probable"
        "DIFFERENT_PROFILE" -> "Perfil diferente o sin coincidencias"
        else -> "Evidencia insuficiente"
    }
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${names[c.deviceAId] ?: "Dispositivo ${c.deviceAId}"} vs ${names[c.deviceBId] ?: "Dispositivo ${c.deviceBId}"}", style = MaterialTheme.typography.titleSmall)
                    Text(Formatters.timestamp(c.timestamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill("$label · ${c.score}/100", tone)
            }
            Spacer(Modifier.height(6.dp))
            Text(c.details, style = MaterialTheme.typography.bodySmall)
            signals.forEach { s ->
                Spacer(Modifier.height(3.dp))
                Text("• ${s.name}: ${if (s.matched) "coincide" else "no coincide"} (${s.weight} pts) — ${s.detail}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
