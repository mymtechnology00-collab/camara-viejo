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
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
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
import com.camprobe.diagnostic.data.local.QrAnalysisEntity
import com.camprobe.diagnostic.ui.CamProbeViewModel
import com.camprobe.diagnostic.ui.components.SectionCard
import com.camprobe.diagnostic.ui.components.StatusPill
import com.camprobe.diagnostic.ui.components.StatusTone
import com.camprobe.diagnostic.util.Formatters
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Composable
fun QrScreen(vm: CamProbeViewModel) {
    val qrList by vm.qrAnalyses.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val selected by vm.selectedDevice.collectAsStateWithLifecycle()
    var qrText by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    LazyColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(title = "Analizador de contenido QR", icon = Icons.Default.QrCodeScanner) {
                Text(
                    "Edición ligera Android 7: pega aquí el contenido del QR leído por otra app (o escrito en la etiqueta). El análisis es local; contraseñas, tokens y claves se redactan antes de guardar, mostrar o exportar. La lectura con cámara/importación de imagen queda reservada a la edición completa 2.0.1.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Etiqueta opcional (ej. caja 1, cámara salón)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = qrText, onValueChange = { qrText = it }, label = { Text("Contenido del QR") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                Spacer(Modifier.height(8.dp))
                Text("Se asociará al dispositivo seleccionado: ${selected?.friendlyName ?: "ninguno (se creará un perfil QR)"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { if (qrText.isBlank()) vm.postMessage("Pega el contenido del QR antes de analizarlo.") else vm.saveQr(qrText, label) }, enabled = !scan.isBusy && qrText.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Analizar contenido QR") }
            }
        }
        if (qrList.isEmpty()) {
            item { SectionCard(title = "QR analizados (0)", icon = Icons.Default.QrCodeScanner) { Text("Aún no hay contenidos QR analizados en esta sesión.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        } else {
            item { Text("QR analizados (${qrList.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
            items(qrList, key = { it.id }) { qr -> QrCard(qr) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun QrCard(qr: QrAnalysisEntity) {
    val tone = when (qr.confidence) { "HIGH" -> StatusTone.OK; "MEDIUM" -> StatusTone.INFO; else -> StatusTone.WARN }
    val fields = remember(qr.fieldsJson) { runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<List<com.camprobe.diagnostic.scanner.QrField>>(qr.fieldsJson) }.getOrDefault(emptyList()) }
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))) {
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
            if (qr.model != null || qr.manufacturer != null) { Spacer(Modifier.height(4.dp)); Text("Modelo: ${qr.model ?: "—"} · Fabricante: ${qr.manufacturer ?: "—"}", style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(4.dp))
            Text("Hash: ${qr.sha256.take(24)}…", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            fields.forEach { f -> Spacer(Modifier.height(2.dp)); Text("• ${f.key} = ${f.value}" + if (f.sensitive) "  [sensible: redactado]" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
