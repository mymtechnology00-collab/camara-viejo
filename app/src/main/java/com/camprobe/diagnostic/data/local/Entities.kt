package com.camprobe.diagnostic.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val status: String = "active",
    val wifiSsid: String? = null,
    val phoneIp: String? = null,
    val subnet: String? = null,
    val summary: String? = null,
    val cloudStatus: String = "UNKNOWN"
)

@Entity(
    tableName = "devices",
    indices = [Index("sessionId"), Index("bluetoothId"), Index("localIp")]
)
data class DeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val friendlyName: String,
    val deviceType: String = "UNKNOWN",
    val bluetoothId: String? = null,
    val bluetoothName: String? = null,
    val localIp: String? = null,
    val macAddress: String? = null,
    val manufacturer: String? = null,
    val model: String? = null,
    val firmware: String? = null,
    val chipset: String? = null,
    val authStatus: String? = null,
    val discoveryTimestamp: Long = System.currentTimeMillis(),
    val lastSeen: Long = System.currentTimeMillis(),
    val confidence: String = "INCONCLUSIVE",
    val confidenceScore: Int = 0,
    val evidence: String = "",
    val notes: String = "",
    val source: String = "MANUAL"
)

@Entity(
    tableName = "ble_observations",
    indices = [Index("sessionId"), Index(value = ["sessionId", "address"])]
)
data class BleObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val address: String,
    val name: String? = null,
    val rssi: Int? = null,
    val manufacturerData: String? = null,
    val serviceUuids: String? = null,
    val connectable: Boolean? = null,
    val firstSeen: Long = System.currentTimeMillis(),
    val lastSeen: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "port_results",
    indices = [Index("sessionId"), Index("deviceId")]
)
data class PortResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long,
    val host: String,
    val port: Int,
    val transport: String,
    val state: String,
    val responseTimeMs: Long? = null,
    val detail: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "findings",
    indices = [Index("sessionId"), Index("deviceId")]
)
data class FindingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long,
    val protocol: String,
    val status: String,
    val endpoint: String? = null,
    val detail: String? = null,
    val evidence: String? = null,
    val authRequired: Boolean? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "gatt_records",
    indices = [Index("sessionId"), Index("deviceId")]
)
data class GattRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long,
    val address: String,
    val serviceUuid: String,
    val characteristicUuid: String,
    val properties: String,
    val readable: Boolean,
    val writable: Boolean,
    val notifiable: Boolean,
    val cccdPresent: Boolean,
    val value: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cloud_snapshots",
    indices = [Index("sessionId"), Index("deviceId")]
)
data class CloudSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long,
    val scenario: String,
    val capturedAt: Long = System.currentTimeMillis(),
    val wifiSsid: String? = null,
    val phoneIp: String? = null,
    val gateway: String? = null,
    val internetAvailable: Boolean = false,
    val dnsResultsJson: String = "[]",
    val localServicesJson: String = "[]",
    val localServicesSummary: String = "",
    val rtspResponded: Boolean = false,
    val note: String = ""
)

@Entity(
    tableName = "observations",
    indices = [Index("sessionId"), Index("deviceId")]
)
data class ObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val category: String,
    val message: String,
    val confidence: String = "CONFIRMED"
)

@Entity(tableName = "qr_analyses", indices = [Index("sessionId"), Index("deviceId")])
data class QrAnalysisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long? = null,
    val label: String? = null,
    val format: String,
    val rawRedacted: String,
    val fieldsJson: String = "[]",
    val identifiersJson: String = "[]",
    val model: String? = null,
    val manufacturer: String? = null,
    val confidence: String = "INCONCLUSIVE",
    val sha256: String,
    val rawLength: Int,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "wifi_snapshots", indices = [Index("sessionId"), Index("deviceId")])
data class WifiSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long? = null,
    val capturedAt: Long = System.currentTimeMillis(),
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
    val networksJson: String = "[]",
    val possibleCameraApsJson: String = "[]",
    val note: String = ""
)

@Entity(tableName = "network_services", indices = [Index("sessionId"), Index("deviceId")])
data class NetworkServiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val source: String,
    val protocol: String,
    val name: String? = null,
    val host: String? = null,
    val port: Int? = null,
    val details: String? = null,
    val confidence: String = "DETECTED"
)

@Entity(tableName = "gatt_events", indices = [Index("sessionId"), Index("deviceId"), Index("address")])
data class GattEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long? = null,
    val address: String,
    val timestamp: Long = System.currentTimeMillis(),
    val type: String,
    val characteristicUuid: String? = null,
    val value: String? = null,
    val detail: String? = null
)

@Entity(tableName = "connectivity_scenarios", indices = [Index("sessionId"), Index("deviceId")])
data class ConnectivityScenarioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long,
    val scenario: String,
    val capturedAt: Long = System.currentTimeMillis(),
    val cameraDetected: Boolean = false,
    val cameraIp: String? = null,
    val phoneWifi: Boolean = false,
    val internetAvailable: Boolean = false,
    val servicesSummary: String = "",
    val rtspResponded: Boolean = false,
    val videoAvailability: String = "NOT_VERIFIED",
    val internetDependency: String = "UNKNOWN",
    val errors: String = "",
    val note: String = ""
)

@Entity(tableName = "video_analyses", indices = [Index("sessionId"), Index("deviceId")])
data class VideoAnalysisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceId: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val rtspStatus: String = "NOT_TESTED",
    val rtspUrl: String? = null,
    val sdpVideoCodecs: String = "",
    val sdpAudioCodecs: String = "",
    val resolution: String? = null,
    val onvifMediaStatus: String = "NOT_TESTED",
    val onvifStreamUri: String? = null,
    val hlsStatus: String = "NOT_TESTED",
    val hlsUrl: String? = null,
    val hlsResolution: String? = null,
    val hlsCodecs: String? = null,
    val httpVideoStatus: String = "NOT_TESTED",
    val webrtcStatus: String = "NOT_TESTED",
    val p2pStatus: String = "NOT_TESTED",
    val verdict: String = "INDETERMINATE",
    val detail: String = ""
)

@Entity(tableName = "comparisons", indices = [Index("sessionId"), Index("deviceAId"), Index("deviceBId")])
data class ComparisonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val deviceAId: Long,
    val deviceBId: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val score: Int = 0,
    val verdict: String = "INSUFFICIENT",
    val signalsJson: String = "[]",
    val details: String = ""
)
