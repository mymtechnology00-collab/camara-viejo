package com.camprobe.diagnostic.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camprobe.diagnostic.data.local.QrAnalysisEntity
import com.camprobe.diagnostic.domain.model.FindingStatus
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.StatusTone
import com.camprobe.diagnostic.ui.components.toneForFinding
import com.camprobe.diagnostic.util.Formatters
import java.io.File
import java.util.UUID

@Composable
fun QrScreen(vm: CamProbeViewModel) {
    val context = LocalContext.current
    val qrList by vm.qrAnalyses.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val selected by vm.selectedDevice.collectAsStateWithLifecycle()
    var label by remember { mutableStateOf("") }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = pendingUri
        pendingUri = null
        if (success && uri != null) vm.saveQrFromImage(uri) else vm.postMessage("No se capturó ninguna imagen.")
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.saveQrFromImage(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "Escáner QR de etiquetas IoT", icon = Icons.Default.QrCodeScanner) {
                Text(
                    "Usa la cámara del sistema o importa una foto. El contenido se analiza localmente; contraseñas, tokens y claves se redactan antes de guardar, mostrar o exportar. Un QR no autoriza por sí solo el acceso a la cámara.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = label, onValueChange = { label = it },
                    label = { Text("Etiqueta opcional (ej. caja 1, cámara salón)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Se asociará al dispositivo seleccionado: ${selected?.friendlyName ?: "ninguno (se creará un perfil QR)"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (!vm.authorizedUse.value) {
                                vm.postMessage("Confirma primero la autorización de uso en Ajustes.")
                            } else if (scan.isBusy) {
                                vm.postMessage("Ya hay una operación en curso.")
                            } else {
                                try {
                                    val dir = File(context.cacheDir, "qr").apply { mkdirs() }
                                    val file = File(dir, "qr_${UUID.randomUUID()}.jpg")
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                    pendingUri = uri
                                    cameraLauncher.launch(uri)
                                } catch (e: Exception) {
                                    vm.postMessage("No se pudo abrir la cámara: ${e.message ?: "error"}")
                                }
                            }
                        },
                        enabled = !scan.isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Cámara")
                    }
                    OutlinedButton(onClick = { galleryLauncher.launch("image/*") }, enabled = !scan.isBusy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Importar imagen")
                    }
                }
                if (scan.isBusy) {
                    Spacer(Modifier.height(6.dp))
                    Text("Procesando operación en curso…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (qrList.isEmpty()) {
            item {
                SectionCard(title = "QR analizados (0)", icon = Icons.Default.QrCodeScanner) {
                    Text("Aún no hay códigos QR analizados en esta sesión.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            item { Text("QR analizados (${qrList.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
            items(qrList, key = { it.id }) { qr -> QrCard(qr) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun QrCard(qr: QrAnalysisEntity) {
    val tone = when (qr.confidence) {
        "HIGH" -> StatusTone.OK
        "MEDIUM" -> StatusTone.INFO
        else -> StatusTone.WARN
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("QR ${qr.format}", style = MaterialTheme.typography.titleMedium)
                    Text(Formatters.timestamp(qr.timestamp) + (qr.label?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill("Confianza ${qr.confidence}", tone)
            }
            Spacer(Modifier.height(6.dp))
            Text(qr.rawRedacted, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            if (qr.model != null || qr.manufacturer != null) {
                Spacer(Modifier.height(4.dp))
                Text("Modelo: ${qr.model ?: "—"} · Fabricante: ${qr.manufacturer ?: "—"}", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(4.dp))
            Text("Hash: ${qr.sha256.take(24)}…", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val fields = remember(qr.fieldsJson) { runCatching { kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<List<com.camprobe.diagnostic.scanner.QrField>>(qr.fieldsJson) }.getOrDefault(emptyList()) }
            if (fields.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                fields.forEach { f ->
                    Text("• ${f.key} = ${f.value}" + if (f.sensitive) "  [sensible: redactado]" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
