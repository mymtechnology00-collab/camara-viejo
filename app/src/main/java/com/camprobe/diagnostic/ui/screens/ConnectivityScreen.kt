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
import androidx.compose.material.icons.filled.Analytics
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camprobe.diagnostic.data.local.ConnectivityScenarioEntity
import com.camprobe.diagnostic.domain.model.ConnectivityScenario
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.DropdownSelector
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.StatusTone
import com.camprobe.diagnostic.util.Formatters

@Composable
fun ConnectivityScreen(vm: CamProbeViewModel) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    val selected by vm.selectedDevice.collectAsStateWithLifecycle()
    val scenarios by vm.connectivityScenarios.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val eligible = devices.filter { !it.localIp.isNullOrBlank() }
    var deviceId by remember { mutableStateOf<Long?>(null) }
    var scenarioCode by remember { mutableStateOf(ConnectivityScenario.A.code) }
    var note by remember { mutableStateOf("") }
    if (deviceId == null || eligible.none { it.id == deviceId }) {
        deviceId = selected?.id?.takeIf { id -> eligible.any { it.id == id } } ?: eligible.firstOrNull()?.id
    }
    val device = eligible.firstOrNull { it.id == deviceId }
    val scenario = ConnectivityScenario.entries.firstOrNull { it.code == scenarioCode } ?: ConnectivityScenario.A
    val list = scenarios.filter { it.deviceId == deviceId }.sortedByDescending { it.capturedAt }

    LazyColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(title = "Prueba de conectividad local (A-D)", icon = Icons.Default.Analytics) {
                Text(
                    "Ejecuta cada escenario manualmente (cambia la red del teléfono o la cámara) y pulsa Registrar. La app comprueba alcance local, servicios TCP/RTSP e internet validado; el vídeo solo se marca confirmado si RTSP responde en este escenario y el análisis de vídeo lo confirma. No se afirma vídeo local solo porque el dispositivo responda a la red.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                if (eligible.isEmpty()) {
                    Text("No hay dispositivos con IP local. Escanea la red y analiza primero.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                } else {
                    DropdownSelector("Dispositivo", device?.let { "${it.friendlyName} · ${it.localIp}" } ?: "Selecciona…", eligible.map { it.id.toString() to "${it.friendlyName} · ${it.localIp}" }, { deviceId = it.toLongOrNull() }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    DropdownSelector("Escenario", scenario.label, ConnectivityScenario.entries.map { it.code to it.label }, { scenarioCode = it }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(note, { note = it }, label = { Text("Observación del escenario (opcional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { if (deviceId != null) vm.runConnectivityScenario(deviceId!!, scenario, note) },
                        enabled = !scan.isBusy && deviceId != null, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (scan.connectivityRunning) "Registrando escenario…" else "Registrar escenario ${scenario.code}") }
                    if (scan.connectivityRunning) {
                        Spacer(Modifier.height(8.dp)); LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Escenarios: A) misma Wi-Fi con internet; B) misma Wi-Fi sin internet; C) teléfono en datos móviles (no alcanza la LAN); D) misma Wi-Fi con Yi IoT cerrada.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (list.isEmpty()) {
            item { SectionCard(title = "Escenarios registrados (0)", icon = Icons.Default.Analytics) { Text("Aún no hay escenarios para este dispositivo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        } else {
            item { Text("Escenarios registrados (${list.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
            items(list, key = { it.id }) { c -> ScenarioCard(c) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ScenarioCard(c: ConnectivityScenarioEntity) {
    val scenario = ConnectivityScenario.entries.firstOrNull { it.code == c.scenario }
    val tone = when {
        c.videoAvailability == "CONFIRMED_LOCAL" -> StatusTone.OK
        c.cameraDetected -> StatusTone.INFO
        else -> StatusTone.WARN
    }
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(scenario?.label ?: "Escenario ${c.scenario}", style = MaterialTheme.typography.titleSmall)
                    Text(Formatters.timestamp(c.capturedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(if (c.cameraDetected) "Cámara detectada" else "No detectada", if (c.cameraDetected) StatusTone.OK else StatusTone.WARN)
            }
            Spacer(Modifier.height(6.dp))
            Text("IP cámara: ${c.cameraIp ?: "—"} · Teléfono en Wi-Fi: ${if (c.phoneWifi) "sí" else "no"} · Internet: ${if (c.internetAvailable) "sí" else "no"} · RTSP respondió: ${if (c.rtspResponded) "sí" else "no"}", style = MaterialTheme.typography.bodySmall)
            Text("Vídeo: ${c.videoAvailability} · Dependencia de internet: ${c.internetDependency}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (c.servicesSummary.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text(c.servicesSummary, style = MaterialTheme.typography.bodySmall) }
            if (c.errors.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text("Errores: ${c.errors}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            if (c.note.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text("Nota: ${c.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
