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
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.camprobe.diagnostic.data.local.BleObservationEntity
import com.camprobe.diagnostic.data.local.GattEventEntity
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.EmptyState
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.StatusTone
import com.camprobe.diagnostic.ui.components.rememberBleReadyLauncher
import com.camprobe.diagnostic.util.Formatters
import kotlinx.coroutines.launch

@Composable
fun BleScreen(vm: CamProbeViewModel, navController: NavController) {
    val observations by vm.bleObservations.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val activeSessionId by vm.activeSessionId.collectAsStateWithLifecycle()
    val authorized by vm.authorizedUse.collectAsStateWithLifecycle()
    val provisioning by vm.provisioningMode.collectAsStateWithLifecycle()
    val gattEvents by vm.gattEvents.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var pendingGattAddress by remember { mutableStateOf<String?>(null) }

    val scanLauncher = rememberBleReadyLauncher(
        onReady = {
            if (vm.authorizedUse.value) vm.startBleScan() else vm.postMessage("Confirma primero la autorización de uso en Ajustes.")
        },
        onDenied = { vm.postMessage(it) }
    )
    val gattLauncher = rememberBleReadyLauncher(
        onReady = {
            val sid = activeSessionId
            val address = pendingGattAddress
            pendingGattAddress = null
            if (sid != null && address != null) {
                if (vm.authorizedUse.value) vm.connectGattByBleAddress(sid, address)
                else vm.postMessage("Confirma primero la autorización de uso en Ajustes.")
            }
        },
        onDenied = {
            pendingGattAddress = null
            vm.postMessage(it)
        }
    )

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "Descubrimiento Bluetooth LE", icon = Icons.Default.Bluetooth) {
                Text(
                    "Pon la cámara en modo configuración y pulsa Escanear. Se muestran nombre, dirección, RSSI, manufacturer data y UUIDs anunciados. " +
                        "La dirección BLE puede ser aleatoria; el nombre CAM_4SFH05250526 es un indicio, no una confirmación de cámara.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                if (scan.bleScanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text("Escaneando durante 15 s…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                }
                Button(
                    onClick = { if (scan.bleScanning) vm.stopBleScan() else scanLauncher() },
                    enabled = !scan.isBusy || scan.bleScanning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(if (scan.bleScanning) Icons.Default.Stop else Icons.Default.BluetoothSearching, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (scan.bleScanning) "Detener escaneo" else "Escanear BLE (15 s)")
                }
                if (!authorized) {
                    Spacer(Modifier.height(8.dp))
                    Text("Los escaneos están bloqueados hasta confirmar la autorización de uso en Ajustes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Modo aprovisionamiento", style = MaterialTheme.typography.titleSmall)
                        Text("Observa GATT y notificaciones 12 s mientras configuras la cámara manualmente; las escrituras siguen deshabilitadas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = provisioning, onCheckedChange = { vm.setProvisioningMode(it) })
                }
            }
        }

        if (scan.gattAddress != null) {
            item {
                SectionCard(title = "Enumerando servicios GATT", icon = Icons.Default.Link) {
                    Text(scan.gattAddress ?: "", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(6.dp))
                    Text(scan.gattStatus ?: "Conectando…", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text("Solo se leen características con permiso READ. No se escriben comandos ni se intenta emparejar sin permiso.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            SectionCard(title = "Cómo comparar antes y después de configurar", icon = Icons.Default.Bluetooth) {
                Text(
                    "1) Escanea con la cámara en modo configuración.\n2) Configura la cámara en Yi IoT y vuelve a CamProbe.\n3) Crea una Nueva sesión y escanea otra vez.\n4) CamProbe marca los dispositivos BLE de la sesión anterior que ya no aparecen. Es un indicio, no una prueba concluyente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (gattEvents.isNotEmpty()) {
            item {
                SectionCard(title = "Línea temporal GATT (${gattEvents.size})", icon = Icons.Default.Link) {
                    Text("Eventos de conexión, descubrimiento, descriptores, lecturas y notificaciones (solo lectura + suscripción CCCD estándar).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    gattEvents.takeLast(16).reversed().forEach { e: GattEventEntity ->
                        Text("${Formatters.shortTimestamp(e.timestamp)} · ${e.type}" + (e.characteristicUuid?.let { " · ${it.take(16)}…" } ?: "") + (e.value?.let { " · $it" } ?: "") + (e.detail?.takeIf { it != e.value }?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        }

        if (observations.isEmpty()) {
            item {
                SectionCard(title = "Dispositivos BLE (${observations.size})", icon = Icons.Default.BluetoothSearching) {
                    EmptyState(
                        title = "Sin dispositivos BLE en esta sesión",
                        body = "Acerca la cámara al teléfono, activa su modo de configuración y vuelve a escanear. En emuladores suele no haber Bluetooth LE disponible."
                    )
                }
            }
        } else {
            item {
                Text(
                    "Dispositivos BLE (${observations.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            items(observations, key = { it.id }) { obs ->
                BleObservationCard(
                    observation = obs,
                    busy = scan.isBusy,
                    authorized = authorized,
                    onGatt = {
                        if (!vm.authorizedUse.value) vm.postMessage("Confirma primero la autorización de uso en Ajustes.")
                        else {
                            pendingGattAddress = obs.address
                            gattLauncher()
                        }
                    },
                    onProfile = {
                        scope.launch {
                            val sid = activeSessionId ?: return@launch
                            val id = vm.findDeviceIdByBluetooth(sid, obs.address)
                            if (id != null) {
                                vm.selectDevice(id)
                                navController.navigate("device/$id")
                            } else {
                                vm.postMessage("El perfil BLE aún no está guardado. Espera un instante y vuelve a intentarlo.")
                            }
                        }
                    }
                )
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun BleObservationCard(
    observation: BleObservationEntity,
    busy: Boolean,
    authorized: Boolean,
    onGatt: () -> Unit,
    onProfile: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(observation.name ?: "(sin nombre)", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(observation.address, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    Formatters.rssiLabel(observation.rssi),
                    when {
                        observation.rssi == null -> StatusTone.NEUTRAL
                        observation.rssi >= -70 -> StatusTone.OK
                        observation.rssi >= -85 -> StatusTone.INFO
                        else -> StatusTone.WARN
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text("Connectable: ${if (observation.connectable == true) "sí" else "no / desconocido"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            observation.manufacturerData?.let {
                Text("Manufacturer data: $it", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            observation.serviceUuids?.let {
                Text("Service UUIDs: $it", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onProfile, modifier = Modifier.weight(1f)) { Text("Ver perfil") }
                Button(onClick = onGatt, enabled = !busy && authorized, modifier = Modifier.weight(1f)) { Text("Enumerar GATT") }
            }
        }
    }
}
