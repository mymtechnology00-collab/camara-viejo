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
    val qr_analyses: List<ReportQr> = emptyList(),
    val wifi_snapshots: List<ReportWifi> = emptyList(),
    val network_services: List<ReportNetworkService> = emptyList(),
    val video_analysis: ReportVideo? = null,
    val connectivity_tests: List<ReportConnectivity> = emptyList(),
    val comparisons: List<ReportComparison> = emptyList(),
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
    val timestamp: String,
    val source: String = "CamProbe",
    val method: String? = null
)

@Serializable
data class ReportProtocols(
    val rtsp: String = "not_tested",
    val onvif: String = "not_tested",
    val http: String = "not_tested",
    val https: String = "not_tested",
    val proprietary: String = "not_tested",
    val hls: String = "not_tested",
    val onvif_media: String = "not_tested",
    val http_video: String = "not_tested",
    val rtp: String = "not_tested",
    val webrtc: String = "not_tested",
    val p2p: String = "not_tested",
    val mqtt: String = "not_tested",
    val websocket: String = "not_tested",
    val ssdp: String = "not_tested",
    val mdns: String = "not_tested",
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


@Serializable
data class ReportQr(
    val timestamp: String,
    val format: String,
    val label: String? = null,
    val raw_redacted: String,
    val fields: List<ReportQrField> = emptyList(),
    val identifiers: List<String> = emptyList(),
    val model: String? = null,
    val manufacturer: String? = null,
    val confidence: String,
    val sha256: String
)

@Serializable
data class ReportQrField(val key: String, val value: String, val category: String, val sensitive: Boolean = false)

@Serializable
data class ReportWifi(
    val captured_at: String,
    val ssid: String? = null,
    val bssid: String? = null,
    val ip_address: String? = null,
    val gateway: String? = null,
    val subnet: String? = null,
    val frequency_mhz: Int? = null,
    val band: String? = null,
    val rssi: Int? = null,
    val link_speed_mbps: Int? = null,
    val internet_available: Boolean = false,
    val wifi_connected: Boolean = false,
    val networks: List<ReportWifiNetwork> = emptyList(),
    val possible_camera_aps: List<String> = emptyList(),
    val note: String? = null
)

@Serializable
data class ReportWifiNetwork(
    val ssid: String,
    val bssid: String? = null,
    val rssi: Int,
    val band: String,
    val security: String,
    val possible_camera_ap: Boolean = false,
    val note: String? = null
)

@Serializable
data class ReportNetworkService(
    val timestamp: String,
    val source: String,
    val protocol: String,
    val name: String? = null,
    val host: String? = null,
    val port: Int? = null,
    val details: String? = null,
    val confidence: String
)

@Serializable
data class ReportVideo(
    val timestamp: String,
    val rtsp_status: String,
    val rtsp_url: String? = null,
    val sdp_video_codecs: String = "",
    val sdp_audio_codecs: String = "",
    val resolution: String? = null,
    val onvif_media_status: String = "NOT_TESTED",
    val onvif_stream_uri: String? = null,
    val hls_status: String = "NOT_TESTED",
    val hls_url: String? = null,
    val hls_resolution: String? = null,
    val hls_codecs: String? = null,
    val http_video_status: String = "NOT_TESTED",
    val webrtc_status: String = "NOT_TESTED",
    val p2p_status: String = "NOT_TESTED",
    val verdict: String,
    val detail: String
)

@Serializable
data class ReportConnectivity(
    val scenario: String,
    val label: String,
    val captured_at: String,
    val camera_detected: Boolean,
    val camera_ip: String? = null,
    val phone_wifi: Boolean,
    val internet_available: Boolean,
    val services_summary: String = "",
    val rtsp_responded: Boolean = false,
    val video_availability: String,
    val internet_dependency: String,
    val errors: String? = null,
    val note: String? = null
)

@Serializable
data class ReportComparison(
    val timestamp: String,
    val device_a_id: Long,
    val device_b_id: Long,
    val device_a_name: String? = null,
    val device_b_name: String? = null,
    val score: Int,
    val verdict: String,
    val verdict_label: String,
    val summary: String,
    val signals: List<ReportComparisonSignal> = emptyList()
)

@Serializable
data class ReportComparisonSignal(val name: String, val matched: Boolean, val strong: Boolean, val weight: Int, val detail: String)

@Serializable
data class ReportWifiNetworkJson(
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
