package com.camprobe.diagnostic.domain.model

/** Estado de una comprobación. "No detectado" nunca equivale a "no soportado". */
enum class FindingStatus(val label: String) {
    CONFIRMED("Confirmado"),
    PROBABLE("Probable"),
    NOT_DETECTED("No detectado"),
    NOT_TESTED("No probado"),
    INCONCLUSIVE("Inconcluso")
}

enum class PortState(val label: String) {
    OPEN("Abierto"),
    CLOSED("Cerrado"),
    FILTERED("Filtrado"),
    TIMEOUT("Timeout"),
    UNKNOWN("Desconocido")
}

enum class Transport(val label: String) {
    TCP("TCP"),
    UDP("UDP")
}

enum class ProtocolType(val label: String) {
    RTSP("RTSP"),
    ONVIF("ONVIF"),
    HTTP("HTTP"),
    HTTPS("HTTPS"),
    PROPRIETARY("Otro / propietario")
}

enum class DeviceType(val label: String) {
    IP_CAMERA("Cámara IP"),
    UNKNOWN_IP_CAMERA("Cámara IP sin confirmar"),
    NETWORK_DEVICE("Dispositivo de red"),
    BLE_DEVICE("Dispositivo Bluetooth"),
    UNKNOWN("Desconocido")
}

enum class ConfidenceLevel(val label: String) {
    CONFIRMED("Confirmado"),
    PROBABLE("Probable"),
    INCONCLUSIVE("Inconcluso"),
    NOT_DETECTED("No detectado"),
    NOT_TESTED("No probado")
}

enum class CloudScenario(val label: String, val shortLabel: String) {
    POWERED_UNCONFIGURED("1. Cámara encendida, sin configurar", "Sin configurar"),
    CONFIGURED_IN_YI_IOT("2. Configurada mediante Yi IoT", "Configurada"),
    IDLE("3. Cámara inactiva (en espera)", "Inactiva"),
    STREAMING_IN_YI_IOT("4. Mostrando vídeo en Yi IoT", "Vídeo activo"),
    NO_INTERNET_LOCAL_ONLY("5. Sin internet, solo conectada al router local", "Solo red local")
}

enum class ConnectivityScenario(val code: String, val label: String) {
    A("A", "A. Cámara en Wi-Fi, teléfono en la misma red, internet activo"),
    B("B", "B. Cámara en Wi-Fi, teléfono en la misma red, internet desactivado"),
    C("C", "C. Cámara en Wi-Fi, teléfono en datos móviles"),
    D("D", "D. Cámara y teléfono en la misma red, Yi IoT cerrada")
}

enum class CloudDependencyStatus(val label: String, val explanation: String) {
    UNKNOWN(
        "Desconocido",
        "Aún no hay instantáneas del procedimiento de comparación."
    ),
    INCONCLUSIVE_REQUIRES_CAPTURE(
        "Inconcluso: requiere captura externa",
        "Las instantáneas locales no bastan para afirmar dependencia de la nube. Se necesita captura de tráfico de la cámara (router con espejo de puerto o Wireshark) y observar DNS/TCP externos."
    ),
    PROBABLE_LOCAL_PATH(
        "Ruta local probable (según escenario declarado)",
        "En el escenario 'sin internet' el servicio RTSP local respondió y el protocolo está confirmado. Esto sugiere que el vídeo local es técnicamente posible; la autenticación de la app y la dependencia de nube no quedan demostradas sin captura externa."
    )
}

data class OnvifCredentials(val username: String, val password: String)

data class BleDeviceInfo(
    val address: String,
    val name: String?,
    val rssi: Int,
    val manufacturerData: String?,
    val serviceUuids: String?,
    val connectable: Boolean
)

data class GattCharacteristicData(
    val serviceUuid: String,
    val characteristicUuid: String,
    val properties: String,
    val readable: Boolean,
    val writable: Boolean,
    val notifiable: Boolean,
    val cccdPresent: Boolean,
    val value: String?,
    val descriptors: List<String> = emptyList()
)

data class GattEventData(
    val timestamp: Long = System.currentTimeMillis(),
    val type: String,
    val characteristicUuid: String? = null,
    val value: String? = null,
    val detail: String? = null
)

data class NetworkScanProgress(
    val done: Int,
    val total: Int,
    val liveHosts: Int,
    val message: String
)

data class AnalysisProgress(
    val step: String,
    val fraction: Float?
)
