package com.camprobe.diagnostic.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.camprobe.diagnostic.data.local.DeviceEntity
import com.camprobe.diagnostic.domain.model.DeviceType
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.AnalyzeDialog
import com.camprobe.diagnostic.ui.components.EmptyState
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.confidenceLabel
import com.camprobe.diagnostic.ui.components.deviceTypeLabel
import com.camprobe.diagnostic.ui.components.rememberBleReadyLauncher
import com.camprobe.diagnostic.ui.components.toneForFinding

@Composable
fun DevicesScreen(vm: CamProbeViewModel, navController: NavController) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    val selected by vm.selectedDevice.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val authorized by vm.authorizedUse.collectAsStateWithLifecycle()
    val networkServices by vm.networkServices.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("all") }
    var analyzeTarget by remember { mutableStateOf<DeviceEntity?>(null) }

    val bleLauncher = rememberBleReadyLauncher(
        onReady = {
            if (vm.authorizedUse.value) {
                vm.startBleScan()
                navController.navigate("ble")
            } else {
                vm.postMessage("Confirma primero la autorización de uso en Ajustes.")
            }
        },
        onDenied = { vm.postMessage(it) }
    )

    val filtered = devices.filter { d ->
        when (filter) {
            "ip" -> d.localIp != null
            "ble" -> d.bluetoothId != null
            "camera" -> d.deviceType == DeviceType.IP_CAMERA.name || d.deviceType == DeviceType.UNKNOWN_IP_CAMERA.name || d.confidence == "CONFIRMED" || d.confidence == "PROBABLE"
            else -> true
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "Dispositivos de la sesión", icon = Icons.Default.Devices) {
                Text(
                    "Los perfiles se crean automáticamente al descubrir dispositivos. Puedes editar nombre, IP, MAC, fabricante y otros datos en Detalles; todas las conclusiones se basan en evidencia observada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { vm.scanLocalNetwork() },
                        enabled = !scan.isBusy && authorized,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.WifiFind, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Red local")
                    }
                    OutlinedButton(
                        onClick = { if (!vm.authorizedUse.value) vm.postMessage("Confirma primero la autorización de uso en Ajustes.") else bleLauncher() },
                        enabled = !scan.isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.BluetoothSearching, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Bluetooth")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { vm.runAdvancedNetworkScan(selected?.id) },
                    enabled = !scan.isBusy && authorized,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.TravelExplore, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (scan.advancedNetworkScanning) "Descubriendo SSDP/mDNS/MQTT/WebSocket…" else "Descubrimiento avanzado (SSDP, mDNS, MQTT, WebSocket)")
                }
            }
        }
        if (networkServices.isNotEmpty()) {
            item {
                SectionCard(title = "Servicios de red (${networkServices.size})", icon = Icons.Default.TravelExplore) {
                    networkServices.take(20).forEach { s ->
                        Text("• ${s.source}/${s.protocol} · ${s.name ?: "sin nombre"} · ${s.host ?: "—"}:${s.port ?: "—"}", style = MaterialTheme.typography.bodySmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        if (!s.details.isNullOrBlank()) Text("  ${s.details.take(260)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (networkServices.size > 20) Text("… y ${networkServices.size - 20} servicio(s) más", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = filter == "all", onClick = { filter = "all" }, label = { Text("Todos (${devices.size})") })
                FilterChip(selected = filter == "camera", onClick = { filter = "camera" }, label = { Text("Cámaras / probables") })
                FilterChip(selected = filter == "ip", onClick = { filter = "ip" }, label = { Text("Con IP") })
                FilterChip(selected = filter == "ble", onClick = { filter = "ble" }, label = { Text("Bluetooth") })
            }
        }

        if (devices.isEmpty()) {
            item {
                SectionCard(title = "Sin dispositivos", icon = Icons.Default.Devices) {
                    EmptyState(
                        title = "Todavía no hay perfiles",
                        body = "Pulsa «Red local» para descubrir hosts de tu Wi-Fi o «Bluetooth» para buscar dispositivos BLE como CAM_4SFH05250526 en modo configuración."
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                SectionCard(title = "Sin resultados", icon = Icons.Default.Devices) {
                    EmptyState(title = "Ningún dispositivo coincide con el filtro", body = "Cambia el filtro para ver todos los perfiles de esta sesión.")
                }
            }
        } else {
            items(filtered, key = { it.id }) { device ->
                DeviceCard(
                    device = device,
                    selected = device.id == selected?.id,
                    busy = scan.isBusy,
                    authorized = authorized,
                    onSelect = { vm.selectDevice(device.id) },
                    onAnalyze = {
                        if (device.localIp.isNullOrBlank()) vm.postMessage("Este perfil no tiene IP local. Edítalo para asignarle una IP de la red local.")
                        else analyzeTarget = device
                    },
                    onDetails = {
                        vm.selectDevice(device.id)
                        navController.navigate("device/${device.id}")
                    }
                )
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }

    analyzeTarget?.let { target ->
        AnalyzeDialog(
            deviceName = target.friendlyName,
            onDismiss = { analyzeTarget = null },
            onConfirm = { creds ->
                analyzeTarget = null
                vm.analyzeDevice(target.id, creds)
            }
        )
    }
}

@Composable
private fun DeviceCard(
    device: DeviceEntity,
    selected: Boolean,
    busy: Boolean,
    authorized: Boolean,
    onSelect: () -> Unit,
    onAnalyze: () -> Unit,
    onDetails: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(device.friendlyName, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${deviceTypeLabel(device.deviceType)} · origen ${device.source}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(confidenceLabel(device.confidence), toneForFinding(device.confidence))
            }
            Spacer(Modifier.height(10.dp))
            if (device.localIp != null) Text("IP: ${device.localIp}" + (device.macAddress?.let { " · MAC $it" } ?: ""), style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
            if (device.bluetoothId != null) Text("BLE: ${device.bluetoothName ?: "(sin nombre)"} · ${device.bluetoothId}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            if (device.manufacturer != null || device.model != null) {
                Text(
                    listOfNotNull(device.manufacturer, device.model, device.firmware).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onSelect, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                    Text(if (selected) "Seleccionado" else "Seleccionar", maxLines = 1)
                }
                Button(
                    onClick = onAnalyze,
                    enabled = !busy && authorized && !device.localIp.isNullOrBlank(),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                ) { Text("Analizar", maxLines = 1) }
                OutlinedButton(onClick = onDetails, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                    Text("Detalles", maxLines = 1)
                }
            }
        }
    }
}
