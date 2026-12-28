package com.camprobe.diagnostic.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

private data class ToolItem(val route: String, val title: String, val subtitle: String, val icon: ImageVector)

private val tools = listOf(
    ToolItem("qr", "Escáner QR", "Cámara o imagen; identifica formato, campos e identificadores y redacta secretos", Icons.Default.QrCodeScanner),
    ToolItem("ble", "BLE GATT Explorer", "Escaneo, GATT, descriptores, notificaciones y modo aprovisionamiento", Icons.Default.Bluetooth),
    ToolItem("wifi", "Wi-Fi Analyzer", "Red actual, redes visibles, banda, posibles SoftAP y cambios", Icons.Default.WifiFind),
    ToolItem("devices", "Network Discovery", "Subred, hosts, puertos, SSDP/UPnP, mDNS, ONVIF, MQTT y WebSocket", Icons.Default.NetworkCheck),
    ToolItem("video", "Video Protocol Analyzer", "RTSP/SDP, ONVIF Media, HLS, HTTP vídeo, RTP, WebRTC y P2P", Icons.Default.CameraAlt),
    ToolItem("connectivity", "Local Connectivity Test", "Escenarios A, B, C y D de independencia de la nube", Icons.Default.Analytics),
    ToolItem("compare", "Device Comparison", "Compara dos cámaras por QR, GATT, fabricante, puertos y protocolos", Icons.Default.Compare),
    ToolItem("devices", "Dispositivos de la sesión", "Perfiles, evidencia y acceso al detalle de cada dispositivo", Icons.Default.Devices),
    ToolItem("reports", "Diagnostic Reports", "Informes JSON, TXT, HTML y PDF", Icons.Default.Description),
    ToolItem("settings", "Settings", "Autorización, permisos, puertos y datos locales", Icons.Default.Settings)
)

@Composable
fun ToolsScreen(navController: NavController) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Laboratorio de diagnóstico", style = MaterialTheme.typography.titleLarge)
            Text(
                "Cada módulo guarda su evidencia en la sesión activa. Un resultado indeterminado o no detectado no equivale a que el protocolo no exista.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
        }
        items(tools.size) { index ->
            val tool = tools[index]
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { navController.navigate(tool.route) },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(tool.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tool.title, style = MaterialTheme.typography.titleMedium)
                        Text(tool.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}
