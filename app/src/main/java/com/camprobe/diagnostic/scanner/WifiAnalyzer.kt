package com.camprobe.diagnostic.scanner

import android.content.Context
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import kotlinx.serialization.Serializable

@Serializable
data class WifiNetworkInfo(
    val ssid: String,
    val bssid: String? = null,
    val rssi: Int,
    val frequencyMhz: Int? = null,
    val band: String = "desconocida",
    val capabilities: String = "",
    val security: String = "desconocida",
    val possibleCameraAp: Boolean = false,
    val note: String? = null
)

data class WifiScanResult(
    val networks: List<WifiNetworkInfo> = emptyList(),
    val error: String? = null
)

data class WifiSnapshotData(
    val ssid: String? = null,
    val bssid: String? = null,
    val ipAddress: String? = null,
    val gateway: String? = null,
    val subnet: String? = null,
    val frequencyMhz: Int? = null,
    val rssi: Int? = null,
    val linkSpeedMbps: Int? = null,
    val internetAvailable: Boolean = false,
    val wifiConnected: Boolean = false,
    val networks: List<WifiNetworkInfo> = emptyList(),
    val possibleCameraAps: List<WifiNetworkInfo> = emptyList(),
    val error: String? = null
)

object WifiAnalyzer {
    private val cameraSsidPatterns = listOf(
        Regex("(?i)^cam[_-]"),
        Regex("(?i)ipcam"),
        Regex("(?i)ipc[_-]"),
        Regex("(?i)yi[_-]?iot"),
        Regex("(?i)yicam"),
        Regex("(?i)smart[_-]?(life|cam)"),
        Regex("(?i)wifi[_-]?cam"),
        Regex("(?i)e27"),
        Regex("(?i)bulb"),
        Regex("(?i)camara"),
        Regex("(?i)camera")
    )

    fun looksLikeCameraSsid(ssid: String): Boolean =
        ssid.isNotBlank() && cameraSsidPatterns.any { it.containsMatchIn(ssid) }

    fun bandForFrequency(freqMhz: Int?): String = when {
        freqMhz == null || freqMhz <= 0 -> "desconocida"
        freqMhz in 2400..2500 -> "2.4 GHz"
        freqMhz in 4900..5900 -> "5 GHz"
        freqMhz in 5925..7125 -> "6 GHz"
        else -> "$freqMhz MHz"
    }

    fun securityForCapabilities(caps: String): String = when {
        caps.contains("WPA3", true) -> "WPA3"
        caps.contains("WPA2", true) -> "WPA2"
        caps.contains("WPA", true) -> "WPA"
        caps.contains("WEP", true) -> "WEP"
        caps.contains("PSK", true) -> "PSK/WPA"
        caps.contains("EAP", true) -> "EAP"
        else -> "Abierta o desconocida"
    }

    fun scanNetworks(context: Context): WifiScanResult {
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
            ?: return WifiScanResult(error = "WifiManager no disponible en este dispositivo.")
        var scanError: String? = null
        try {
            @Suppress("DEPRECATION")
            wifi.startScan()
        } catch (e: SecurityException) {
            scanError = "Faltan permisos para escanear redes Wi-Fi."
        } catch (e: Exception) {
            scanError = "No se pudo iniciar el escaneo Wi-Fi: ${e.message?.take(120)}"
        }
        if (scanError == null) {
            try { Thread.sleep(1500) } catch (_: InterruptedException) {}
        }
        val results: List<ScanResult> = try {
            @Suppress("DEPRECATION")
            wifi.scanResults.orEmpty()
        } catch (e: SecurityException) {
            return WifiScanResult(error = "Android denegó la lectura de redes Wi-Fi (permiso de ubicación/Wi-Fi cercano).")
        } catch (e: Exception) {
            return WifiScanResult(error = "No se pudieron leer las redes Wi-Fi: ${e.message?.take(120)}")
        }
        val bySsid = LinkedHashMap<String, WifiNetworkInfo>()
        results.forEach { result ->
            val ssid = cleanSsid(result)
            if (ssid.isNullOrBlank()) return@forEach
            val freq = result.frequency.takeIf { it > 0 }
            val info = WifiNetworkInfo(
                ssid = ssid,
                bssid = result.BSSID?.uppercase(),
                rssi = result.level,
                frequencyMhz = freq,
                band = bandForFrequency(freq),
                capabilities = result.capabilities?.take(180) ?: "",
                security = securityForCapabilities(result.capabilities ?: ""),
                possibleCameraAp = looksLikeCameraSsid(ssid),
                note = if (looksLikeCameraSsid(ssid)) "El nombre coincide con un patrón frecuente de cámara/IoT; no confirma que sea la cámara." else null
            )
            val existing = bySsid[ssid]
            if (existing == null || info.rssi > existing.rssi) bySsid[ssid] = info
        }
        val networks = bySsid.values.sortedByDescending { it.rssi }
        return WifiScanResult(networks = networks, error = scanError)
    }

    fun currentSnapshot(context: Context, scan: WifiScanResult): WifiSnapshotData {
        val net = LocalNetworkProvider.snapshot(context)
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        var ssid: String? = null
        var bssid: String? = null
        var freq: Int? = null
        var rssi: Int? = null
        var speed: Int? = null
        try {
            @Suppress("DEPRECATION")
            val info = wifi?.connectionInfo
            if (info != null) {
                @Suppress("DEPRECATION")
                ssid = info.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
                bssid = info.bssid?.uppercase()?.takeIf { it.isNotBlank() }
                @Suppress("DEPRECATION")
                freq = info.frequency.takeIf { it > 0 }
                rssi = info.rssi
                speed = info.linkSpeed
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
        if (ssid == null) ssid = net.ssid
        val networks = scan.networks
        return WifiSnapshotData(
            ssid = ssid,
            bssid = bssid,
            ipAddress = net.phoneIp,
            gateway = net.gateway,
            subnet = net.subnetCidr,
            frequencyMhz = freq,
            rssi = rssi,
            linkSpeedMbps = speed,
            internetAvailable = CloudProbe.isInternetValidated(context),
            wifiConnected = net.wifiConnected,
            networks = networks,
            possibleCameraAps = networks.filter { it.possibleCameraAp },
            error = scan.error ?: net.error
        )
    }

    private fun cleanSsid(result: ScanResult): String? {
        val legacy = try {
            @Suppress("DEPRECATION")
            result.SSID
        } catch (_: Exception) {
            null
        }
        val fromWifiSsid = try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                result.wifiSsid?.toString()?.trim('"')
            } else null
        } catch (_: Exception) {
            null
        }
        val raw = legacy?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
            ?: fromWifiSsid?.takeIf { it.isNotBlank() && !it.startsWith("WifiSsid") }
        return raw?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }
}
