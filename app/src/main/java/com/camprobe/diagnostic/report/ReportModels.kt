package com.camprobe.diagnostic.report

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DiagnosticReport(
    val application: String = "CamProbe",
    val application_version: String,
    val generated_at: String,
    val generated_at_epoch_ms: Long,
    val session: ReportSession,
    val device: ReportDevice? = null,
    val bluetooth: ReportBluetooth = ReportBluetooth(),
    val network: ReportNetwork = ReportNetwork(),
    val protocols: ReportProtocols = ReportProtocols(),
    val cloud_dependency: ReportCloud = ReportCloud(),
    val observations: List<ReportObservation> = emptyList(),
    val gatt_services: List<ReportGattCharacteristic> = emptyList(),
    val assessment: ReportAssessment,
    val limitations: List<String>,
    val confidence: String
)

@Serializable
data class ReportSession(
    val id: Long,
    val name: String,
    val started_at: String,
    val finished_at: String? = null,
    val status: String,
    val wifi_ssid: String? = null,
    val phone_ip: String? = null,
    val subnet: String? = null
)

@Serializable
data class ReportDevice(
    val name: String,
    val type: String,
    @SerialName("ip_address") val ipAddress: String? = null,
    @SerialName("mac_address") val macAddress: String? = null,
    val manufacturer: String? = null,
    val model: String? = null,
    val firmware: String? = null,
    val chipset: String? = null,
    val bluetooth_identifier: String? = null,
    val authentication_status: String? = null,
    val confidence: String,
    val confidence_label: String,
    val confidence_score: Int,
    val diagnostic_confidence: String,
    val evidence: List<String> = emptyList(),
    val notes: String? = null,
    val discovery_timestamp: String,
    val last_seen: String,
    val source: String
)

@Serializable
data class ReportBluetooth(
    val discovered: Boolean = false,
    val bluetooth_identifier: String? = null,
    val bluetooth_name: String? = null,
    val rssi: Int? = null,
    val rssi_label: String? = null,
    val manufacturer_data: String? = null,
    val service_uuids: String? = null,
    val connectable: Boolean? = null,
    val services: List<ReportGattCharacteristic> = emptyList(),
    val note: String = ""
)

@Serializable
data class ReportGattCharacteristic(
    val service_uuid: String,
    val characteristic_uuid: String,
    val properties: String,
    val readable: Boolean = false,
    val writable: Boolean = false,
    val notifiable: Boolean = false,
    val cccd_present: Boolean = false,
    val value: String? = null
)

@Serializable
data class ReportNetwork(
    val discovered: Boolean = false,
    val ip_address: String? = null,
    val mac_address: String? = null,
    val subnet: String? = null,
    val wifi_ssid: String? = null,
    val phone_ip: String? = null,
    val gateway: String? = null,
    val ports: List<ReportPort> = emptyList(),
    val open_ports: List<Int> = emptyList()
)

@Serializable
data class ReportPort(
    val port: Int,
    val transport: String,
    val state: String,
    val state_label: String,
    val response_time_ms: Long? = null,
    val detail: String? = null,
    val timestamp: String
)

@Serializable
data class ReportFinding(
    val protocol: String,
    val status: String,
    val status_label: String,
    val endpoint: String? = null,
    val detail: String? = null,
    val evidence: String? = null,
    val auth_required: Boolean? = null,
    val timestamp: String
)

@Serializable
data class ReportProtocols(
    val rtsp: String = "not_tested",
    val onvif: String = "not_tested",
    val http: String = "not_tested",
    val https: String = "not_tested",
    val proprietary: String = "not_tested",
    val details: List<ReportFinding> = emptyList()
)

@Serializable
data class ReportCloud(
    val status: String = "unknown",
    val status_label: String = "Desconocido",
    val explanation: String = "",
    val snapshots: List<ReportCloudSnapshot> = emptyList(),
    val caveat: String = "Android no permite capturar el tráfico de otros dispositivos. Las instantáneas solo registran la red del teléfono y los servicios del dispositivo; para demostrar dependencia de nube se requiere Wireshark o captura en el router."
)

@Serializable
data class ReportCloudSnapshot(
    val scenario: String,
    val scenario_label: String,
    val captured_at: String,
    val wifi_ssid: String? = null,
    val phone_ip: String? = null,
    val gateway: String? = null,
    val internet_available: Boolean,
    val dns_results: List<ReportDns>,
    val local_services: List<ReportLocalService>,
    val rtsp_responded: Boolean,
    val note: String? = null
)

@Serializable
data class ReportDns(
    val domain: String,
    val addresses: List<String> = emptyList(),
    val error: String? = null,
    val elapsed_ms: Long? = null
)

@Serializable
data class ReportLocalService(
    val port: Int,
    val state: String,
    val state_label: String,
    val response_time_ms: Long? = null
)

@Serializable
data class ReportObservation(
    val timestamp: String,
    val category: String,
    val message: String,
    val confidence: String,
    val confidence_label: String
)

@Serializable
data class ReportAssessment(
    val local_video_direct_possible: String,
    val rtsp_available: String,
    val onvif_available: String,
    val proprietary_p2p_possible: String,
    val cloud_auth_required: String,
    val can_work_without_internet: String,
    val independent_android_integration_feasible: String,
    val firmware_modification_needed: String,
    val additional_analysis_required: List<String>,
    val summary: String
)
