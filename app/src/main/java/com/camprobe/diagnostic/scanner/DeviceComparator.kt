package com.camprobe.diagnostic.scanner

import com.camprobe.diagnostic.data.local.DeviceEntity
import com.camprobe.diagnostic.data.local.FindingEntity
import com.camprobe.diagnostic.data.local.GattRecordEntity
import com.camprobe.diagnostic.data.local.QrAnalysisEntity
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class ComparisonSignal(
    val name: String,
    val matched: Boolean,
    val strong: Boolean,
    val weight: Int,
    val detail: String
)

data class ComparisonResult(
    val score: Int,
    val verdict: String,
    val verdictLabel: String,
    val signals: List<ComparisonSignal>,
    val summary: String,
    val signalsJson: String
)

object DeviceComparator {
    fun compare(
        a: DeviceEntity,
        b: DeviceEntity,
        qrA: List<QrAnalysisEntity>,
        qrB: List<QrAnalysisEntity>,
        gattA: List<GattRecordEntity>,
        gattB: List<GattRecordEntity>,
        findingsA: List<FindingEntity>,
        findingsB: List<FindingEntity>,
        openPortsA: Set<Int>,
        openPortsB: Set<Int>
    ): ComparisonResult {
        if (a.id == b.id) {
            val sig = listOf(ComparisonSignal("Mismo perfil", true, true, 100, "Es el mismo identificador interno de dispositivo."))
            return build(100, "SAME_PROFILE", sig, "Es el mismo perfil; elige dos dispositivos distintos.")
        }
        val signals = mutableListOf<ComparisonSignal>()
        var conflict = false

        val mfrA = a.manufacturer?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val mfrB = b.manufacturer?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val modelA = a.model?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val modelB = b.model?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        if (mfrA != null && mfrB != null && modelA != null && modelB != null) {
            val both = mfrA == mfrB && modelA == modelB
            if (!both) conflict = true
            signals.add(ComparisonSignal("Fabricante y modelo", both, true, 25, if (both) "Coinciden: ${a.manufacturer} ${a.model}" else "No coinciden: ${a.manufacturer}/${a.model} frente a ${b.manufacturer}/${b.model}"))
        } else if (mfrA != null && mfrB != null && mfrA != mfrB) {
            conflict = true
            signals.add(ComparisonSignal("Fabricante", false, true, 15, "Fabricantes distintos: ${a.manufacturer} frente a ${b.manufacturer}"))
        } else if (modelA != null && modelB != null && modelA != modelB) {
            conflict = true
            signals.add(ComparisonSignal("Modelo", false, true, 15, "Modelos distintos: ${a.model} frente a ${b.model}"))
        } else {
            signals.add(ComparisonSignal("Fabricante/modelo", false, true, 20, "Información insuficiente en uno o ambos perfiles."))
        }

        val hashA = qrA.map { it.sha256 }.toSet()
        val hashB = qrB.map { it.sha256 }.toSet()
        if (hashA.isNotEmpty() && hashB.isNotEmpty()) {
            val sameQr = hashA.intersect(hashB).isNotEmpty()
            signals.add(ComparisonSignal("Contenido QR idéntico", sameQr, true, 25, if (sameQr) "El hash del QR coincide; el mismo código puede repetirse en varios dispositivos, no es prueba única." else "Los QR analizados no coinciden."))
            val idsA = qrA.flatMap { it.identifiersJson.split("\"") }.filter { it.length >= 6 }.toSet()
            val idsB = qrB.flatMap { it.identifiersJson.split("\"") }.filter { it.length >= 6 }.toSet()
            val overlap = idsA.intersect(idsB)
            if (overlap.isNotEmpty()) {
                signals.add(ComparisonSignal("Identificadores QR", true, true, 15, "Coinciden ${overlap.size} identificador(es) extraído(s) del QR."))
            }
        } else {
            signals.add(ComparisonSignal("QR", false, true, 20, "Uno o ambos dispositivos no tienen QR analizado."))
        }

        val servicesA = gattA.map { it.serviceUuid }.toSet()
        val servicesB = gattB.map { it.serviceUuid }.toSet()
        if (servicesA.isNotEmpty() && servicesB.isNotEmpty()) {
            val common = servicesA.intersect(servicesB)
            val union = servicesA.union(servicesB)
            val jaccard = if (union.isEmpty()) 0.0 else common.size.toDouble() / union.size
            val matched = jaccard >= 0.5
            if (!matched && common.isEmpty()) conflict = true
            signals.add(ComparisonSignal("Servicios GATT", matched, true, (30 * jaccard).roundToInt(), "Servicios comunes: ${common.size}/${union.size} (Jaccard ${(jaccard * 100).roundToInt()}%)."))
        } else {
            signals.add(ComparisonSignal("Servicios GATT", false, true, 25, "Uno o ambos dispositivos no tienen GATT enumerado."))
        }

        val protocolsA = findingsA.filter { it.status == "CONFIRMED" || it.status == "PROBABLE" }.map { it.protocol }.toSet()
        val protocolsB = findingsB.filter { it.status == "CONFIRMED" || it.status == "PROBABLE" }.map { it.protocol }.toSet()
        val unionProtocols = protocolsA.union(protocolsB)
        val commonProtocols = protocolsA.intersect(protocolsB)
        if (unionProtocols.isNotEmpty()) {
            val jaccard = commonProtocols.size.toDouble() / unionProtocols.size
            val matched = commonProtocols.isNotEmpty() && jaccard >= 0.5
            signals.add(ComparisonSignal("Protocolos confirmados", matched, true, (20 * jaccard).roundToInt(), "Protocolos comunes: ${commonProtocols.joinToString(", ").ifBlank { "ninguno" }}."))
        } else {
            signals.add(ComparisonSignal("Protocolos", false, true, 15, "Sin protocolos confirmados en uno o ambos perfiles."))
        }

        val unionPorts = openPortsA.union(openPortsB)
        val commonPorts = openPortsA.intersect(openPortsB)
        if (unionPorts.isNotEmpty()) {
            val jaccard = commonPorts.size.toDouble() / unionPorts.size
            val matched = commonPorts.isNotEmpty() && jaccard >= 0.5
            signals.add(ComparisonSignal("Puertos abiertos", matched, false, 10, "Puertos comunes: ${commonPorts.sorted().joinToString(", ").ifBlank { "ninguno" }}."))
        }

        val sameBleName = !a.bluetoothName.isNullOrBlank() && a.bluetoothName.equals(b.bluetoothName, ignoreCase = true)
        signals.add(ComparisonSignal("Nombre BLE", sameBleName, false, if (sameBleName) 5 else 0, if (sameBleName) "Mismo nombre BLE (${a.bluetoothName}); por sí solo NO demuestra que sean idénticas." else "Nombres BLE distintos o ausentes; no es concluyente."))

        val score = signals.sumOf { if (it.matched) it.weight else 0 }.coerceIn(0, 100)
        val strongMatches = signals.count { it.matched && it.strong }
        val anyData = gattA.isNotEmpty() || gattB.isNotEmpty() || findingsA.isNotEmpty() || findingsB.isNotEmpty() || qrA.isNotEmpty() || qrB.isNotEmpty()
        val verdict = when {
            conflict && strongMatches == 0 -> "DIFFERENT_PROFILE"
            strongMatches >= 2 && score >= 50 -> "SAME_FAMILY_PROBABLE"
            conflict -> "DIFFERENT_PROFILE"
            !anyData -> "INSUFFICIENT_EVIDENCE"
            score >= 35 -> "INSUFFICIENT_EVIDENCE"
            else -> "DIFFERENT_PROFILE"
        }
        val summary = when (verdict) {
            "SAME_FAMILY_PROBABLE" -> "Comparten al menos $strongMatches señales independientes fuertes; es probable que pertenezcan a la misma familia o configuración, no una certeza."
            "DIFFERENT_PROFILE" -> "No hay señales suficientes para agruparlos como la misma familia; hay diferencias o pocos datos comparables."
            else -> "Datos insuficientes para decidir. Se necesitan GATT, QR, fabricante/modelo y protocolos de ambos dispositivos."
        }
        return build(score, verdict, signals, summary)
    }

    private fun build(score: Int, verdict: String, signals: List<ComparisonSignal>, summary: String): ComparisonResult {
        val label = when (verdict) {
            "SAME_PROFILE" -> "Mismo perfil"
            "SAME_FAMILY_PROBABLE" -> "Misma familia: probable"
            "DIFFERENT_PROFILE" -> "Perfil diferente o sin coincidencias"
            else -> "Evidencia insuficiente"
        }
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }.encodeToString(kotlinx.serialization.builtins.ListSerializer(ComparisonSignal.serializer()), signals)
        return ComparisonResult(score, verdict, label, signals, summary, json)
    }
}
