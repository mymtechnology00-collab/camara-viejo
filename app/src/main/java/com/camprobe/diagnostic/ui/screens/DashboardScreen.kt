package com.camprobe.diagnostic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.camprobe.diagnostic.data.local.DeviceEntity
import com.camprobe.diagnostic.data.local.SessionEntity
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.AnalyzeDialog
import com.camprobe.diagnostic.ui.components.DevicePickerDialog
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.confidenceLabel
import com.camprobe.diagnostic.ui.components.deviceTypeLabel
import com.camprobe.diagnostic.ui.components.rememberBleReadyLauncher
import com.camprobe.diagnostic.ui.components.toneForFinding
import com.camprobe.diagnostic.ui.theme.DeepNavy
import com.camprobe.diagnostic.ui.theme.DeepTeal
import com.camprobe.diagnostic.util.Formatters

@Composable
fun DashboardScreen(vm: CamProbeViewModel, navController: NavController) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val selected by vm.selectedDevice.collectAsStateWithLifecycle()
    val sessionPorts by vm.sessionPorts.collectAsStateWithLifecycle()
    val sessionFindings by vm.sessionFindings.collectAsStateWithLifecycle()
    val authorized by vm.authorizedUse.collectAsStateWithLifecycle()
    val activeSession by vm.activeSession.collectAsStateWithLifecycle()

    var showPicker by remember { mutableStateOf(false) }
    var analyzeTarget by remember { mutableStateOf<DeviceEntity?>(null) }
    var fullTarget by remember { mutableStateOf<DeviceEntity?>(null) }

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

    val openPorts = sessionPorts.count { it.transport == "TCP" && it.state == "OPEN" }
    val confirmedProtocols = sessionFindings.count { it.status == "CONFIRMED" }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            BoxHero(
                deviceCount = devices.size,
                openPorts = openPorts,
                confirmedProtocols = confirmedProtocols,
                sessionName = activeSession?.name
            )
        }

        if (!authorized) {
            item {
                SectionCard(title = "Autorización requerida", icon = Icons.Default.Security) {
                    Text(
                        "CamProbe solo debe usarse en redes y dispositivos propios o para los que tengas autorización explícita. Confirma este punto en Ajustes para habilitar los escaneos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { navController.navigate("settings") }) { Text("Ir a Ajustes") }
                }
            }
        }

        if (scan.isBusy) {
            item {
                SectionCard(title = "Estado del escaneo", icon = Icons.Default.Analytics) {
                    val (title, detail) = when {
                        scan.bleScanning -> "Buscando dispositivos BLE…" to "Escaneo activo durante 15 segundos. Mantén la cámara en modo configuración."
                        scan.networkScanning -> "Descubriendo la red local…" to (scan.networkProgress?.message ?: "Explorando hosts…")
                        scan.analyzingDeviceId != null -> "Analizando dispositivo…" to (scan.analysisProgress?.step ?: "Trabajando…")
                        scan.gattAddress != null -> "Enumerando GATT…" to (scan.gattStatus ?: "Conectando…")
                        scan.capturingCloud -> "Capturando instantánea de red…" to "Resolviendo DNS y comprobando servicios locales."
                        scan.advancedNetworkScanning -> "Descubrimiento avanzado…" to "SSDP/UPnP, mDNS, ONVIF, MQTT y WebSocket."
                        scan.videoDeviceId != null -> "Analizando protocolos de vídeo…" to (scan.videoProgress?.step ?: "RTSP, ONVIF Media, HLS y HTTP vídeo.")
                        scan.connectivityRunning -> "Registrando escenario de conectividad…" to "Comprobando alcance local, servicios y RTSP."
                        scan.comparing -> "Comparando dispositivos…" to "QR, GATT, fabricante, puertos y protocolos."
                        scan.wifiScanning -> "Escaneando Wi-Fi…" to "Leyendo red actual y redes visibles."
                        else -> "" to ""
                    }
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    val progress = scan.networkProgress?.let { if (it.total > 0) it.done.toFloat() / it.total else null }
                        ?: scan.analysisProgress?.fraction
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        item {
            SectionCard(title = "Acciones de diagnóstico", icon = Icons.Default.CameraAlt) {
                Button(
                    onClick = {
                        if (!vm.authorizedUse.value) vm.postMessage("Confirma primero la autorización de uso en Ajustes.") else bleLauncher()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !scan.isBusy,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.BluetoothSearching, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Escanear Bluetooth LE", fontWeight = FontWeight.SemiBold)
                        Text("Busca CAM_… y dispositivos en modo configuración", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                    }
                }
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { vm.scanLocalNetwork() },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !scan.isBusy,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.WifiFind, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text("Escanear red local", fontWeight = FontWeight.SemiBold)
                        Text("Descubre IP, MAC y hosts de tu subred (máx. /24)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val target = selected
                        if (target == null) {
                            vm.postMessage("Selecciona un dispositivo en la lista o en Dispositivos.")
                        } else if (target.localIp.isNullOrBlank()) {
                            vm.postMessage("El dispositivo seleccionado no tiene IP local. Edita su perfil o elige uno de red.")
                        } else {
                            analyzeTarget = target
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !scan.isBusy && selected?.localIp != null,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text("Analizar dispositivo seleccionado", fontWeight = FontWeight.SemiBold)
                        Text(
                            selected?.let { "${it.friendlyName} · ${it.localIp ?: "sin IP"}" } ?: "Ninguno seleccionado",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Dispositivo seleccionado",
                icon = Icons.Default.CameraAlt,
                trailing = { TextButton(onClick = { showPicker = true }) { Text("Elegir") } }
            ) {
                val current = selected
                if (current == null) {
                    Text(
                        "Ninguno. Elige un dispositivo descubierto para analizarlo o vincularlo al informe.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(current.friendlyName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(current.localIp, current.bluetoothId, deviceTypeLabel(current.deviceType)).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(confidenceLabel(current.confidence), toneForFinding(current.confidence))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { navController.navigate("device/${current.id}") }, modifier = Modifier.weight(1f)) {
                            Text("Ver detalles")
                        }
                        Button(
                            onClick = {
                                if (current.localIp.isNullOrBlank()) vm.postMessage("El dispositivo seleccionado no tiene IP local. Edita su perfil o elige uno de red.")
                                else analyzeTarget = current
                            },
                            enabled = !scan.isBusy && authorized,
                            modifier = Modifier.weight(1f)
                        ) { Text("Analizar") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (current.localIp.isNullOrBlank()) vm.postMessage("El dispositivo seleccionado no tiene IP local. Edita su perfil o elige uno de red.")
                            else fullTarget = current
                        },
                        enabled = !scan.isBusy && authorized && !current.localIp.isNullOrBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Diagnóstico completo (red, puertos, protocolos, vídeo, Wi-Fi)") }
                }
            }
        }

        item {
            SectionCard(
                title = "Dispositivos (${devices.size})",
                icon = Icons.Default.CheckCircle,
                trailing = { TextButton(onClick = { navController.navigate("devices") }) { Text("Ver todos") } }
            ) {
                if (devices.isEmpty()) {
                    Text(
                        "Aún no hay dispositivos. Ejecuta un escaneo BLE o de red local.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        devices.take(4).forEach { device ->
                            MiniDeviceRow(
                                device = device,
                                selected = device.id == selected?.id,
                                onClick = { vm.selectDevice(device.id) },
                                onDetails = {
                                    vm.selectDevice(device.id)
                                    navController.navigate("device/${device.id}")
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "Sesiones recientes", icon = Icons.Default.Analytics) {
                if (sessions.isEmpty()) {
                    Text("Se creará una sesión al iniciar el primer escaneo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sessions.take(5).forEach { session ->
                            SessionRow(session = session, isActive = session.id == activeSession?.id) {
                                navController.navigate("reports?sessionId=${session.id}")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }

    if (showPicker) {
        DevicePickerDialog(
            devices = devices,
            selectedId = selected?.id,
            onSelect = { vm.selectDevice(it) },
            onDismiss = { showPicker = false }
        )
    }
    analyzeTarget?.let { target ->
        AnalyzeDialog(
            deviceName = target.friendlyName,
            onDismiss = { analyzeTarget = null },
            onConfirm = { credentials ->
                analyzeTarget = null
                vm.analyzeDevice(target.id, credentials)
            }
        )
    }
    fullTarget?.let { target ->
        AnalyzeDialog(
            deviceName = target.friendlyName,
            onDismiss = { fullTarget = null },
            onConfirm = { credentials ->
                fullTarget = null
                vm.runFullDiagnostic(target.id, credentials)
            }
        )
    }
}

@Composable
private fun BoxHero(deviceCount: Int, openPorts: Int, confirmedProtocols: Int, sessionName: String?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(listOf(DeepNavy, DeepTeal)), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Text("CamProbe", style = MaterialTheme.typography.headlineMedium, color = Color.White)
        Spacer(Modifier.height(2.dp))
        Text(
            "Descubrimiento y diagnóstico de cámaras IP · solo dispositivos autorizados",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFB9DED8)
        )
        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            HeroMetric("Dispositivos", deviceCount.toString())
            HeroMetric("Puertos abiertos", openPorts.toString())
            HeroMetric("Protocolos confirmados", confirmedProtocols.toString())
        }
        Spacer(Modifier.height(10.dp))
        Text(
            sessionName?.let { "Sesión activa: $it" } ?: "Preparando sesión…",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF8FD5CB)
        )
    }
}

@Composable
private fun HeroMetric(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFB9DED8))
    }
}

@Composable
private fun MiniDeviceRow(device: DeviceEntity, selected: Boolean, onClick: () -> Unit, onDetails: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.friendlyName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(device.localIp, device.bluetoothId, deviceTypeLabel(device.deviceType)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(confidenceLabel(device.confidence), toneForFinding(device.confidence))
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = onDetails) { Text("Detalles") }
        }
    }
}

@Composable
private fun SessionRow(session: SessionEntity, isActive: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(session.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    Formatters.shortTimestamp(session.startedAt) + (session.finishedAt?.let { " → " + Formatters.shortTimestamp(it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isActive) StatusPill("Activa", com.camprobe.diagnostic.ui.components.StatusTone.OK) else StatusPill("Cerrada", com.camprobe.diagnostic.ui.components.StatusTone.NEUTRAL)
        }
    }
}
