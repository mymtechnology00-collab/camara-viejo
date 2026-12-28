package com.camprobe.diagnostic.data.repository

import android.content.Context
import android.net.wifi.WifiManager
import androidx.room.withTransaction
import com.camprobe.diagnostic.BuildConfig
import com.camprobe.diagnostic.data.local.BleObservationEntity
import com.camprobe.diagnostic.data.local.CamProbeDatabase
import com.camprobe.diagnostic.data.local.CloudSnapshotEntity
import com.camprobe.diagnostic.data.local.ComparisonEntity
import com.camprobe.diagnostic.data.local.ConnectivityScenarioEntity
import com.camprobe.diagnostic.data.local.GattEventEntity
import com.camprobe.diagnostic.data.local.NetworkServiceEntity
import com.camprobe.diagnostic.data.local.QrAnalysisEntity
import com.camprobe.diagnostic.data.local.VideoAnalysisEntity
import com.camprobe.diagnostic.data.local.WifiSnapshotEntity
import com.camprobe.diagnostic.data.local.DeviceEntity
import com.camprobe.diagnostic.data.local.FindingEntity
import com.camprobe.diagnostic.data.local.GattRecordEntity
import com.camprobe.diagnostic.data.local.ObservationEntity
import com.camprobe.diagnostic.data.local.PortResultEntity
import com.camprobe.diagnostic.data.local.SessionEntity
import com.camprobe.diagnostic.data.prefs.SettingsStore
import com.camprobe.diagnostic.domain.model.AnalysisProgress
import com.camprobe.diagnostic.domain.model.BleDeviceInfo
import com.camprobe.diagnostic.domain.model.CloudDependencyStatus
import com.camprobe.diagnostic.domain.model.CloudScenario
import com.camprobe.diagnostic.domain.model.ConfidenceLevel
import com.camprobe.diagnostic.domain.model.ConnectivityScenario
import com.camprobe.diagnostic.domain.model.DeviceType
import com.camprobe.diagnostic.domain.model.FindingStatus
import com.camprobe.diagnostic.domain.model.GattCharacteristicData
import com.camprobe.diagnostic.domain.model.GattEventData
import com.camprobe.diagnostic.domain.model.NetworkScanProgress
import com.camprobe.diagnostic.domain.model.OnvifCredentials
import com.camprobe.diagnostic.domain.model.PortState
import com.camprobe.diagnostic.domain.model.ProtocolType
import com.camprobe.diagnostic.report.DiagnosticReport
import com.camprobe.diagnostic.report.ReportBuilder
import com.camprobe.diagnostic.scanner.CloudProbe
import com.camprobe.diagnostic.scanner.DeviceComparator
import com.camprobe.diagnostic.scanner.HlsProbe
import com.camprobe.diagnostic.scanner.HttpProbe
import com.camprobe.diagnostic.scanner.MdnsProbe
import com.camprobe.diagnostic.scanner.MqttProbe
import com.camprobe.diagnostic.scanner.QrAnalyzer
import com.camprobe.diagnostic.scanner.SsdpProbe
import com.camprobe.diagnostic.scanner.WebSocketProbe
import com.camprobe.diagnostic.scanner.WebSocketProbeResult
import com.camprobe.diagnostic.scanner.WifiAnalyzer
import com.camprobe.diagnostic.scanner.HttpProbeResult
import com.camprobe.diagnostic.scanner.LocalNetworkProvider
import com.camprobe.diagnostic.scanner.NetworkDiscoveryResult
import com.camprobe.diagnostic.scanner.NetworkScanner
import com.camprobe.diagnostic.scanner.OnvifEndpointResult
import com.camprobe.diagnostic.scanner.OnvifProbe
import com.camprobe.diagnostic.scanner.PortScanner
import com.camprobe.diagnostic.scanner.RtspProbe
import com.camprobe.diagnostic.scanner.RtspProbeResult
import com.camprobe.diagnostic.util.Formatters
import com.camprobe.diagnostic.util.Ipv4Utils
import com.camprobe.diagnostic.util.PortListParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URL
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

class CamProbeRepository(
    private val context: Context,
    private val db: CamProbeDatabase,
    val settings: SettingsStore
) {
    private val sessionDao = db.sessionDao()
    private val deviceDao = db.deviceDao()
    private val bleDao = db.bleDao()
    private val portDao = db.portDao()
    private val findingDao = db.findingDao()
    private val gattDao = db.gattDao()
    private val cloudDao = db.cloudDao()
    private val observationDao = db.observationDao()
    private val maintenanceDao = db.maintenanceDao()
    private val qrDao = db.qrDao()
    private val wifiDao = db.wifiDao()
    private val networkServiceDao = db.networkServiceDao()
    private val gattEventDao = db.gattEventDao()
    private val connectivityDao = db.connectivityDao()
    private val videoDao = db.videoDao()
    private val comparisonDao = db.comparisonDao()
    private val sessionMutex = Mutex()
    private val analysisMutex = Mutex()
    private val networkMutex = Mutex()
    private val reportJson = Json { encodeDefaults = true }

    fun observeSessions(): Flow<List<SessionEntity>> = sessionDao.observeAll()
    fun observeSession(id: Long): Flow<SessionEntity?> = sessionDao.observeById(id)
    fun observeDevices(sessionId: Long): Flow<List<DeviceEntity>> = deviceDao.observeBySession(sessionId)
    fun observeDevice(deviceId: Long): Flow<DeviceEntity?> = deviceDao.observeById(deviceId)
    fun observeBle(sessionId: Long): Flow<List<BleObservationEntity>> = bleDao.observeBySession(sessionId)
    fun observePorts(deviceId: Long): Flow<List<PortResultEntity>> = portDao.observeByDevice(deviceId)
    fun observeFindings(deviceId: Long): Flow<List<FindingEntity>> = findingDao.observeByDevice(deviceId)
    fun observeGatt(deviceId: Long): Flow<List<GattRecordEntity>> = gattDao.observeByDevice(deviceId)
    fun observeCloud(sessionId: Long): Flow<List<CloudSnapshotEntity>> = cloudDao.observeBySession(sessionId)
    fun observeObservations(sessionId: Long): Flow<List<ObservationEntity>> = observationDao.observeBySession(sessionId)
    fun observeSessionPorts(sessionId: Long): Flow<List<PortResultEntity>> = portDao.observeBySession(sessionId)
    fun observeSessionFindings(sessionId: Long): Flow<List<FindingEntity>> = findingDao.observeBySession(sessionId)
    fun observeQr(sessionId: Long): Flow<List<QrAnalysisEntity>> = qrDao.observeBySession(sessionId)
    fun observeWifi(sessionId: Long): Flow<List<WifiSnapshotEntity>> = wifiDao.observeBySession(sessionId)
    fun observeNetworkServices(sessionId: Long): Flow<List<NetworkServiceEntity>> = networkServiceDao.observeBySession(sessionId)
    fun observeGattEvents(sessionId: Long): Flow<List<GattEventEntity>> = gattEventDao.observeBySession(sessionId)
    fun observeConnectivity(sessionId: Long): Flow<List<ConnectivityScenarioEntity>> = connectivityDao.observeBySession(sessionId)
    fun observeVideo(sessionId: Long): Flow<List<VideoAnalysisEntity>> = videoDao.observeBySession(sessionId)
    fun observeComparisons(sessionId: Long): Flow<List<ComparisonEntity>> = comparisonDao.observeBySession(sessionId)
    fun observeAllDevices(): Flow<List<DeviceEntity>> = deviceDao.observeAll()

    suspend fun sessionsOnce(): List<SessionEntity> = sessionDao.listAll()
    suspend fun devicesOnce(sessionId: Long): List<DeviceEntity> = deviceDao.listBySession(sessionId)
    suspend fun allDevicesOnce(): List<DeviceEntity> = deviceDao.listAll()
    suspend fun deviceOnce(deviceId: Long): DeviceEntity? = deviceDao.getById(deviceId)
    suspend fun sessionOnce(sessionId: Long): SessionEntity? = sessionDao.getById(sessionId)

    suspend fun ensureActiveSession(): Long = sessionMutex.withLock { ensureActiveSessionLocked() }

    private suspend fun ensureActiveSessionLocked(): Long {
        val stored = settings.activeSessionId
        if (stored > 0L && sessionDao.getById(stored) != null) return stored
        val latest = sessionDao.latest()
        if (latest != null) {
            settings.activeSessionId = latest.id
            return latest.id
        }
        val id = sessionDao.insert(
            SessionEntity(
                name = "Sesión 1",
                startedAt = System.currentTimeMillis(),
                status = "active"
            )
        )
        settings.activeSessionId = id
        return id
    }

    suspend fun startNewSession(): Long = sessionMutex.withLock {
        val currentId = ensureActiveSessionLocked()
        val current = sessionDao.getById(currentId)
        if (current != null) {
            val deviceCount = deviceDao.listBySession(currentId).size
            sessionDao.update(
                current.copy(
                    finishedAt = System.currentTimeMillis(),
                    status = "completed",
                    summary = "Sesión cerrada. $deviceCount dispositivo(s) registrado(s)."
                )
            )
        }
        val nextIndex = sessionDao.count() + 1
        val newId = sessionDao.insert(
            SessionEntity(
                name = "Sesión $nextIndex",
                startedAt = System.currentTimeMillis(),
                status = "active"
            )
        )
        settings.activeSessionId = newId
        settings.lastSelectedDeviceId = null
        newId
    }

    suspend fun clearAllData(): Long = sessionMutex.withLock {
        db.withTransaction {
            maintenanceDao.deleteObservations()
            maintenanceDao.deleteCloud()
            maintenanceDao.deleteGatt()
            maintenanceDao.deleteFindings()
            maintenanceDao.deletePorts()
            maintenanceDao.deleteBle()
            maintenanceDao.deleteDevices()
            maintenanceDao.deleteSessions()
        }
        settings.activeSessionId = 0L
        settings.lastSelectedDeviceId = null
        ensureActiveSessionLocked()
    }

    suspend fun recordBleDevice(sessionId: Long, info: BleDeviceInfo) {
        val now = System.currentTimeMillis()
        val existingBle = bleDao.find(sessionId, info.address)
        val isNewBle = existingBle == null
        if (existingBle == null) {
            bleDao.insert(
                BleObservationEntity(
                    sessionId = sessionId,
                    address = info.address,
                    name = info.name,
                    rssi = info.rssi,
                    manufacturerData = info.manufacturerData,
                    serviceUuids = info.serviceUuids,
                    connectable = info.connectable,
                    firstSeen = now,
                    lastSeen = now
                )
            )
        } else {
            bleDao.update(
                existingBle.copy(
                    name = info.name ?: existingBle.name,
                    rssi = info.rssi,
                    manufacturerData = info.manufacturerData ?: existingBle.manufacturerData,
                    serviceUuids = info.serviceUuids ?: existingBle.serviceUuids,
                    connectable = info.connectable,
                    lastSeen = now
                )
            )
        }
        val bluetoothName = info.name
        val camLike = bluetoothName?.trim()?.uppercase()?.startsWith("CAM") == true
        val existingDevice = deviceDao.findByBluetoothId(sessionId, info.address)
        val deviceId: Long
        if (existingDevice == null) {
            val evidence = buildString {
                append("Observación BLE: nombre=${bluetoothName ?: "sin nombre"}, dirección=${info.address}, RSSI=${info.rssi} dBm")
                info.manufacturerData?.let { append("; manufacturer data=$it") }
                info.serviceUuids?.let { append("; service UUIDs=$it") }
                if (camLike) append("\nEl nombre anunciado comienza por CAM_; es un indicio de interfaz de configuración, no confirma que sea una cámara ni que transporte vídeo.")
            }
            deviceId = deviceDao.insert(
                DeviceEntity(
                    sessionId = sessionId,
                    friendlyName = bluetoothName ?: "BLE ${info.address.takeLast(5)}",
                    deviceType = DeviceType.BLE_DEVICE.name,
                    bluetoothId = info.address,
                    bluetoothName = bluetoothName,
                    discoveryTimestamp = now,
                    lastSeen = now,
                    confidence = if (camLike) ConfidenceLevel.PROBABLE.name else ConfidenceLevel.INCONCLUSIVE.name,
                    confidenceScore = if (camLike) 20 else 5,
                    evidence = evidence,
                    source = "BLE"
                )
            )
        } else {
            deviceId = existingDevice.id
            deviceDao.update(
                existingDevice.copy(
                    bluetoothName = bluetoothName ?: existingDevice.bluetoothName,
                    lastSeen = now
                )
            )
        }
        if (isNewBle) {
            observationDao.insert(
                ObservationEntity(
                    sessionId = sessionId,
                    deviceId = deviceId,
                    timestamp = now,
                    category = "BLE",
                    message = "Dispositivo BLE detectado: ${info.name ?: "(sin nombre)"} · ${info.address} · RSSI ${info.rssi} dBm",
                    confidence = ConfidenceLevel.CONFIRMED.name
                )
            )
        }
    }

    suspend fun finishBleScan(sessionId: Long): Int {
        val sessions = sessionDao.listAll()
        val index = sessions.indexOfFirst { it.id == sessionId }
        val previous = sessions.drop(index + 1).firstOrNull() ?: return 0
        val current = bleDao.listBySession(sessionId).map { it.address }.toSet()
        val missing = bleDao.listBySession(previous.id).filter { it.address !in current }
        if (missing.isNotEmpty()) {
            observationDao.insertAll(
                missing.map { old ->
                    ObservationEntity(
                        sessionId = sessionId,
                        deviceId = deviceDao.findByBluetoothId(sessionId, old.address)?.id,
                        timestamp = System.currentTimeMillis(),
                        category = "BLE",
                        message = "Dispositivo BLE de la sesión anterior ya no aparece: ${old.name ?: "(sin nombre)"} · ${old.address}. Si la cámara salió del modo de configuración puede ser esperado; un escaneo BLE aislado no lo confirma.",
                        confidence = ConfidenceLevel.INCONCLUSIVE.name
                    )
                }
            )
        }
        return missing.size
    }

    suspend fun findDeviceIdByBluetooth(sessionId: Long, address: String): Long? =
        deviceDao.findByBluetoothId(sessionId, address)?.id

    suspend fun updateDevice(device: DeviceEntity) {
        val existing = deviceDao.getById(device.id)
        val rawIp = device.localIp?.trim()?.ifBlank { null }
        val normalizedIp = rawIp?.let {
            Ipv4Utils.parse(it)?.let(Ipv4Utils::format)
                ?: throw IllegalArgumentException("Dirección IPv4 no válida: $it")
        }
        val normalized = device.copy(
            friendlyName = device.friendlyName.trim().ifBlank { "Dispositivo sin nombre" },
            localIp = normalizedIp,
            macAddress = device.macAddress?.trim()?.ifBlank { null }?.uppercase(),
            manufacturer = device.manufacturer?.trim()?.ifBlank { null },
            model = device.model?.trim()?.ifBlank { null },
            firmware = device.firmware?.trim()?.ifBlank { null },
            chipset = device.chipset?.trim()?.ifBlank { null },
            bluetoothId = device.bluetoothId?.trim()?.ifBlank { null },
            bluetoothName = device.bluetoothName?.trim()?.ifBlank { null },
            notes = device.notes.trim()
        )
        if (existing != null && existing.localIp != normalized.localIp) {
            portDao.deleteForDevice(device.id)
            findingDao.deleteForDevice(device.id)
            val evidence = buildString {
                if (normalized.bluetoothId != null) {
                    append("Perfil Bluetooth: ${normalized.bluetoothName ?: "(sin nombre)"} (${normalized.bluetoothId})")
                    append('\n')
                }
                append("IP cambiada manualmente (${existing.localIp ?: "sin IP"} → ${normalized.localIp ?: "sin IP"}). Los resultados anteriores de puertos y protocolos se descartaron; vuelve a analizar el dispositivo.")
            }
            deviceDao.update(
                normalized.copy(
                    deviceType = if (normalized.localIp != null) DeviceType.NETWORK_DEVICE.name else normalized.deviceType,
                    confidence = ConfidenceLevel.INCONCLUSIVE.name,
                    confidenceScore = 0,
                    evidence = evidence,
                    authStatus = null
                )
            )
            observationDao.insert(
                ObservationEntity(
                    sessionId = normalized.sessionId,
                    deviceId = normalized.id,
                    timestamp = System.currentTimeMillis(),
                    category = "PERFIL",
                    message = "IP modificada manualmente a ${normalized.localIp ?: "sin IP"}; se descartaron puertos y hallazgos previos para evitar datos obsoletos.",
                    confidence = ConfidenceLevel.CONFIRMED.name
                )
            )
        } else {
            deviceDao.update(normalized)
        }
    }

    suspend fun scanLocalNetwork(
        sessionId: Long,
        onProgress: (NetworkScanProgress) -> Unit
    ): Result<NetworkDiscoveryResult> = networkMutex.withLock {
        runCatching {
            withContext(Dispatchers.IO) {
                val snapshot = LocalNetworkProvider.snapshot(context)
                if (!snapshot.isValid) error(snapshot.error ?: "No se pudo determinar la red local.")
                val session = sessionDao.getById(sessionId) ?: error("La sesión no existe.")
                sessionDao.update(
                    session.copy(
                        wifiSsid = snapshot.ssid,
                        phoneIp = snapshot.phoneIp,
                        subnet = snapshot.subnetCidr
                    )
                )
                val multicastLock = acquireMulticastLock()
                val result = try {
                    NetworkScanner.discover(snapshot, onProgress)
                } finally {
                    releaseMulticastLock(multicastLock)
                }
                val now = System.currentTimeMillis()
                result.hosts.forEach { host ->
                    val existing = deviceDao.findByIp(sessionId, host.ip)
                    val cameraHints = host.openPorts.filter { it in CAMERA_HINT_PORTS }
                    val onvif = host.onvifDiscovered
                    val score = when {
                        onvif -> 40
                        cameraHints.isNotEmpty() -> 15
                        else -> 0
                    }
                    val evidence = buildString {
                        append("Descubrimiento en red local (${snapshot.subnetCidr ?: "?"}): IP ${host.ip}")
                        host.mac?.let { append("; MAC $it") }
                        if (host.openPorts.isNotEmpty()) append("; puertos abiertos: ${host.openPorts.joinToString(", ")}")
                        if (cameraHints.isNotEmpty()) append("; incluye puertos frecuentes de cámaras (un puerto abierto no confirma protocolo)")
                        if (host.seenInArp) append("; presente en tabla ARP")
                        if (onvif) append("; WS-Discovery ONVIF recibido (anuncio NetworkVideoTransmitter)")
                        host.advertisedScopes?.let { append("; scopes: $it") }
                    }
                    val type = when {
                        onvif -> DeviceType.UNKNOWN_IP_CAMERA.name
                        else -> DeviceType.NETWORK_DEVICE.name
                    }
                    val confidence = when {
                        onvif -> ConfidenceLevel.PROBABLE.name
                        cameraHints.isNotEmpty() -> ConfidenceLevel.INCONCLUSIVE.name
                        else -> ConfidenceLevel.INCONCLUSIVE.name
                    }
                    if (existing == null) {
                        deviceDao.insert(
                            DeviceEntity(
                                sessionId = sessionId,
                                friendlyName = "Dispositivo ${host.ip}",
                                deviceType = type,
                                localIp = host.ip,
                                macAddress = host.mac,
                                discoveryTimestamp = now,
                                lastSeen = now,
                                confidence = confidence,
                                confidenceScore = score,
                                evidence = evidence,
                                source = "NETWORK"
                            )
                        )
                    } else {
                        val bestScore = maxOf(existing.confidenceScore, score)
                        val newConfidence = when {
                            bestScore >= 70 -> ConfidenceLevel.CONFIRMED.name
                            bestScore >= 35 -> ConfidenceLevel.PROBABLE.name
                            else -> existing.confidence
                        }
                        val newType = when {
                            existing.deviceType == DeviceType.IP_CAMERA.name -> existing.deviceType
                            existing.deviceType == DeviceType.UNKNOWN_IP_CAMERA.name -> existing.deviceType
                            onvif -> DeviceType.UNKNOWN_IP_CAMERA.name
                            else -> existing.deviceType
                        }
                        deviceDao.update(
                            existing.copy(
                                macAddress = host.mac ?: existing.macAddress,
                                lastSeen = now,
                                evidence = when {
                                    existing.evidence.isBlank() -> evidence
                                    existing.evidence.contains(evidence) -> existing.evidence
                                    else -> existing.evidence + "\n" + evidence
                                },
                                deviceType = newType,
                                confidence = newConfidence,
                                confidenceScore = bestScore
                            )
                        )
                    }
                    observationDao.insert(
                        ObservationEntity(
                            sessionId = sessionId,
                            deviceId = deviceDao.findByIp(sessionId, host.ip)?.id,
                            timestamp = now,
                            category = "RED",
                            message = "Host ${host.ip} detectado; abiertos: ${host.openPorts.joinToString(", ").ifBlank { "ninguno en puertos de descubrimiento" }}; MAC: ${host.mac ?: "no disponible"}; WS-Discovery: ${if (onvif) "sí" else "sin respuesta"}",
                            confidence = ConfidenceLevel.CONFIRMED.name
                        )
                    )
                }
                sessionDao.update(
                    (sessionDao.getById(sessionId) ?: session).copy(
                        summary = "Red ${snapshot.ssid ?: snapshot.subnetCidr ?: "local"}: ${result.hosts.size} dispositivo(s) local(es)."
                    )
                )
                result
            }
        }
    }

    suspend fun analyzeDevice(
        sessionId: Long,
        deviceId: Long,
        credentials: OnvifCredentials? = null,
        onProgress: (AnalysisProgress) -> Unit = {}
    ): Result<Unit> = analysisMutex.withLock {
        runCatching {
            withContext(Dispatchers.IO) {
                val session = sessionDao.getById(sessionId) ?: error("La sesión no existe.")
                val device = deviceDao.getById(deviceId) ?: error("El dispositivo no existe.")
                val ip = device.localIp ?: error("El dispositivo no tiene IP local. Edita el perfil y asigna su IP antes de analizarlo.")
                val snapshot = LocalNetworkProvider.snapshot(context)
                if (!snapshot.isValid) error(snapshot.error ?: "No se pudo determinar la red local.")
                LocalNetworkProvider.localGatewayMismatch(ip, snapshot)?.let { error(it) }
                val now = System.currentTimeMillis()
                val maybeCredentials = credentials?.takeIf { it.username.isNotBlank() }

                onProgress(AnalysisProgress("Analizando puertos TCP y sondas UDP…", 0.10f))
                val tcpPorts = settings.currentPorts().ifEmpty { PortListParser.DEFAULT_TCP_PORTS }
                val timeoutMs = settings.tcpTimeoutMs.value
                val tcpOutcomes = PortScanner.scanTcp(ip, tcpPorts, timeoutMs, concurrency = 24)
                val udpOutcomes = coroutineScope {
                    PortListParser.UDP_PROBE_PORTS.map { port ->
                        async { PortScanner.probeUdp(ip, port, timeoutMs = 800) }
                    }.awaitAll()
                }
                val portEntities = buildList {
                    tcpOutcomes.forEach { o ->
                        add(
                            PortResultEntity(
                                sessionId = sessionId, deviceId = deviceId, host = ip, port = o.port,
                                transport = "TCP", state = o.state.name, responseTimeMs = o.responseTimeMs,
                                detail = o.detail, timestamp = now
                            )
                        )
                    }
                    udpOutcomes.forEach { o ->
                        add(
                            PortResultEntity(
                                sessionId = sessionId, deviceId = deviceId, host = ip, port = o.port,
                                transport = "UDP", state = o.state.name, responseTimeMs = o.responseTimeMs,
                                detail = o.detail, timestamp = now
                            )
                        )
                    }
                }
                if (deviceDao.getById(deviceId)?.localIp != ip) {
                    error("La IP del dispositivo cambió durante el análisis; se descartaron los resultados para evitar datos obsoletos.")
                }
                portDao.deleteForDevice(deviceId)
                portDao.insertAll(portEntities)
                val openTcp = tcpOutcomes.filter { it.state == PortState.OPEN }.map { it.port }.toSortedSet()

                // ---------- RTSP ----------
                onProgress(AnalysisProgress("Comprobando RTSP (OPTIONS/DESCRIBE)…", 0.35f))
                val rtspCandidates = openTcp.filter { it in RTSP_PORTS }.sorted()
                var rtspOptions: RtspProbeResult? = null
                var rtspDescribe: RtspProbeResult? = null
                var rtspPort: Int? = null
                val rtspAttempts = mutableListOf<String>()
                for (port in rtspCandidates) {
                    val options = RtspProbe.probe(ip, port, method = "OPTIONS", timeoutMs = 1600)
                    if (options.responded) {
                        rtspOptions = options
                        rtspPort = port
                        if (options.statusCode == 200) {
                            rtspDescribe = RtspProbe.probe(ip, port, method = "DESCRIBE", timeoutMs = 1900)
                        }
                        break
                    } else {
                        rtspAttempts.add("$port: ${options.error ?: "sin respuesta RTSP"}")
                    }
                }
                val rtspConfirmed = rtspOptions != null
                val rtspAuth = rtspOptions?.authRequired == true || rtspDescribe?.authRequired == true
                val rtspScheme = rtspOptions?.authScheme ?: rtspDescribe?.authScheme
                val rtspMethods = rtspOptions?.publicMethods.orEmpty()
                val rtspDetail: String
                val rtspFinding: FindingEntity
                val confirmedOptions = rtspOptions
                val confirmedDescribe = rtspDescribe
                val confirmedRtspPort = rtspPort
                if (rtspConfirmed && confirmedOptions != null && confirmedRtspPort != null) {
                    rtspDetail = buildString {
                        append("OPTIONS respondió: ${confirmedOptions.statusLine}")
                        if (rtspMethods.isNotEmpty()) append("; métodos públicos: ${rtspMethods.joinToString(", ")}")
                        confirmedDescribe?.let { d ->
                            append("; DESCRIBE raíz: ${d.statusLine}")
                            append("; SDP con vídeo: ${if (d.hasVideoMedia) "sí" else "no detectado"}")
                        } ?: append("; DESCRIBE raíz: no realizado")
                        append("; autenticación: ${if (rtspAuth) "requerida (${rtspScheme ?: "reto observado"})" else "sin reto en las peticiones realizadas"}")
                    }
                    rtspFinding = FindingEntity(
                        sessionId = sessionId, deviceId = deviceId, protocol = ProtocolType.RTSP.name,
                        status = FindingStatus.CONFIRMED.name,
                        endpoint = "rtsp://$ip:$confirmedRtspPort/",
                        detail = rtspDetail,
                        evidence = "Respuesta RTSP real: ${confirmedOptions.statusLine}" + (confirmedDescribe?.let { "; DESCRIBE: ${it.statusLine}; vídeo SDP: ${it.hasVideoMedia}" } ?: ""),
                        authRequired = rtspAuth,
                        timestamp = now
                    )
                } else {
                    rtspDetail = if (rtspCandidates.isEmpty()) {
                        "No hay puertos RTSP abiertos entre los puertos analizados (${rtspCandidates.joinToString(", ").ifBlank { "ninguno de la lista configurada" }}). No se concluye que RTSP no esté soportado."
                    } else {
                        "Los puertos abiertos ${rtspCandidates.joinToString(", ")} no respondieron como RTSP: ${rtspAttempts.joinToString("; ")}. No detectado en estas pruebas."
                    }
                    rtspFinding = FindingEntity(
                        sessionId = sessionId, deviceId = deviceId, protocol = ProtocolType.RTSP.name,
                        status = FindingStatus.NOT_DETECTED.name,
                        detail = rtspDetail,
                        evidence = if (rtspAttempts.isNotEmpty()) rtspAttempts.joinToString("; ") else "Sin puertos RTSP abiertos",
                        authRequired = null,
                        timestamp = now
                    )
                }

                // ---------- HTTP / HTTPS ----------
                onProgress(AnalysisProgress("Detectando interfaces HTTP/HTTPS…", 0.50f))
                val httpsCandidates = openTcp.filter { it in HTTPS_PORTS }.sorted()
                val rtspConfirmedPorts = if (rtspConfirmed && rtspPort != null) setOf(rtspPort) else emptySet()
                val httpCandidates = openTcp.filter { it !in HTTPS_PORTS && it !in rtspConfirmedPorts }.take(12).sorted()
                val httpResponses = mutableListOf<Pair<Int, HttpProbeResult>>()
                val httpFailures = mutableListOf<String>()
                for (port in httpCandidates) {
                    val result = HttpProbe.probeHttp(ip, port, timeoutMs = 1800)
                    if (result.responded) httpResponses.add(port to result) else httpFailures.add("$port: ${result.error ?: "sin HTTP"}")
                }
                val httpConfirmed = httpResponses.isNotEmpty()
                val httpAuth = httpResponses.any { it.second.authRequired }
                val httpScheme = httpResponses.firstNotNullOfOrNull { it.second.authScheme }
                val httpBrandText = buildString {
                    httpResponses.forEach { (_, r) ->
                        r.server?.let { append(it).append(' ') }
                        r.title?.let { append(it).append(' ') }
                    }
                }
                val httpDetail = if (httpConfirmed) {
                    httpResponses.joinToString("; ") { (port, r) ->
                        "http://$ip:$port/ → HTTP ${r.statusCode ?: "?"}" +
                            (r.server?.let { "; Server: $it" } ?: "") +
                            (r.title?.let { "; título: \"$it\"" } ?: "") +
                            (if (r.authRequired) "; autenticación ${r.authScheme ?: "requerida"}" else "")
                    }
                } else if (httpCandidates.isEmpty()) {
                    "Sin puertos HTTP abiertos entre los puertos analizados."
                } else {
                    "Puertos abiertos probados (${httpCandidates.joinToString(", ")}): ninguno respondió con una interfaz HTTP. ${httpFailures.joinToString("; ").take(260)}"
                }
                val httpFinding = FindingEntity(
                    sessionId = sessionId, deviceId = deviceId, protocol = ProtocolType.HTTP.name,
                    status = if (httpConfirmed) FindingStatus.CONFIRMED.name else FindingStatus.NOT_DETECTED.name,
                    endpoint = if (httpConfirmed) "http://$ip:${httpResponses.first().first}/" else null,
                    detail = httpDetail,
                    evidence = if (httpConfirmed) "Respuesta HTTP real recibida en ${httpResponses.joinToString(", ") { it.first.toString() }}" else "Ninguna respuesta HTTP válida",
                    authRequired = if (httpConfirmed) httpAuth else null,
                    timestamp = now
                )

                val httpsResponses = mutableListOf<Pair<Int, HttpProbeResult>>()
                val httpsFailures = mutableListOf<String>()
                for (port in httpsCandidates) {
                    val result = HttpProbe.probeHttps(ip, port, timeoutMs = 2200)
                    if (result.responded) httpsResponses.add(port to result)
                    else httpsFailures.add("$port: ${result.error ?: "handshake TLS fallido"}")
                }
                val httpsConfirmed = httpsResponses.isNotEmpty()
                val httpsTlsFailed = httpsFailures.any { it.contains("TLS", ignoreCase = true) || it.contains("certificado", ignoreCase = true) || it.contains("handshake", ignoreCase = true) }
                val httpsFinding = FindingEntity(
                    sessionId = sessionId, deviceId = deviceId, protocol = ProtocolType.HTTPS.name,
                    status = when {
                        httpsConfirmed -> FindingStatus.CONFIRMED.name
                        httpsCandidates.isNotEmpty() && httpsTlsFailed -> FindingStatus.INCONCLUSIVE.name
                        else -> FindingStatus.NOT_DETECTED.name
                    },
                    endpoint = if (httpsConfirmed) "https://$ip:${httpsResponses.first().first}/" else if (httpsCandidates.isNotEmpty()) "https://$ip:${httpsCandidates.first()}/" else null,
                    detail = when {
                        httpsConfirmed -> httpsResponses.joinToString("; ") { (port, r) ->
                            "https://$ip:$port/ → HTTP ${r.statusCode ?: "?"}" +
                                (r.server?.let { "; Server: $it" } ?: "") +
                                (r.title?.let { "; título: \"$it\"" } ?: "")
                        }
                        httpsCandidates.isEmpty() -> "Sin puertos HTTPS abiertos entre los puertos analizados."
                        else -> "Puertos TLS abiertos (${httpsCandidates.joinToString(", ")}) pero la conexión segura falló: ${httpsFailures.joinToString("; ").take(320)}. No se desactiva la verificación TLS."
                    },
                    evidence = if (httpsConfirmed) "Respuesta HTTPS real recibida" else httpsFailures.joinToString("; ").take(300).ifBlank { "Sin puertos HTTPS abiertos" },
                    authRequired = if (httpsConfirmed) httpsResponses.any { it.second.authRequired } else null,
                    timestamp = now
                )

                // ---------- ONVIF ----------
                onProgress(AnalysisProgress("Comprobando ONVIF (WS-Discovery y SOAP)…", 0.65f))
                val multicastLock = acquireMulticastLock()
                val discoveredOnvif = try {
                    OnvifProbe.discover(snapshot.phoneIp, timeoutMs = 2400)
                } catch (_: Exception) {
                    emptyList()
                } finally {
                    releaseMulticastLock(multicastLock)
                }
                val matchingOnvif = discoveredOnvif.filter { d ->
                    d.sourceIp == ip || d.xaddrs.any { urlHost(it) == ip }
                }
                val xaddrs = matchingOnvif.flatMap { it.xaddrs }.filter { urlHost(it) == ip }.distinct()
                val onvifHttpPorts = (openTcp.filter { it in ONVIF_HTTP_PORTS } + httpResponses.map { it.first }).distinct().sorted()
                val candidateEndpoints = (xaddrs + onvifHttpPorts.map { "http://$ip:$it/onvif/device_service" })
                    .distinct().take(5)
                var onvifEndpoint: OnvifEndpointResult? = null
                val onvifAttempts = mutableListOf<String>()
                for (url in candidateEndpoints) {
                    val r = OnvifProbe.probeEndpoint(url, maybeCredentials, timeoutMs = 2600)
                    onvifAttempts.add("$url → HTTP ${r.statusCode ?: "?"}" + (r.error?.let { " ($it)" } ?: ""))
                    if (r.confirmed) {
                        onvifEndpoint = r
                        break
                    }
                }
                val confirmedOnvifEndpoint = onvifEndpoint
                val onvifConfirmed = confirmedOnvifEndpoint?.confirmed == true || matchingOnvif.isNotEmpty()
                val onvifInfo = confirmedOnvifEndpoint?.deviceInfo
                val onvifDetail = when {
                    confirmedOnvifEndpoint?.confirmed == true -> buildString {
                        append("Servicio ONVIF confirmado en ${confirmedOnvifEndpoint.endpoint}. ${confirmedOnvifEndpoint.evidence}")
                        confirmedOnvifEndpoint.deviceInfo?.let { info ->
                            append("; dispositivo: fabricante=${info.manufacturer ?: "?"}, modelo=${info.model ?: "?"}, firmware=${info.firmware ?: "?"}, hardware=${info.hardwareId ?: "?"}")
                        }
                        confirmedOnvifEndpoint.mediaSupported?.let { append("; Media=${if (it) "anunciado" else "no anunciado"}") }
                        confirmedOnvifEndpoint.ptzSupported?.let { append("; PTZ=${if (it) "anunciado" else "no anunciado"}") }
                        if (confirmedOnvifEndpoint.authWithCredentials == false) append("; credenciales aportadas rechazadas")
                    }
                    matchingOnvif.isNotEmpty() -> "WS-Discovery recibió ProbeMatch ONVIF (${matchingOnvif.first().scopes ?: "sin scopes"}). Endpoint no confirmado por SOAP: ${onvifAttempts.joinToString("; ").ifBlank { "sin URL de dispositivo" }}. La respuesta WS-Discovery es evidencia de soporte ONVIF; no se obtuvo información del dispositivo."
                    onvifAttempts.any { it.contains("401") || it.contains("403") } -> "Endpoints ONVIF candidatos respondieron con autenticación requerida o sin confirmación SOAP: ${onvifAttempts.joinToString("; ")}. No se confirma ONVIF sin respuesta SOAP ni WS-Discovery."
                    else -> "Sin respuesta WS-Discovery ni confirmación SOAP ONVIF en los endpoints probados. ${onvifAttempts.joinToString("; ").take(260)}. No detectado en estas pruebas."
                }
                val onvifFinding = FindingEntity(
                    sessionId = sessionId, deviceId = deviceId, protocol = ProtocolType.ONVIF.name,
                    status = when {
                        onvifConfirmed -> FindingStatus.CONFIRMED.name
                        onvifAttempts.any { it.contains("401") || it.contains("403") } -> FindingStatus.INCONCLUSIVE.name
                        else -> FindingStatus.NOT_DETECTED.name
                    },
                    endpoint = confirmedOnvifEndpoint?.endpoint ?: xaddrs.firstOrNull() ?: if (onvifConfirmed) "ws-discovery://$ip" else null,
                    detail = onvifDetail,
                    evidence = confirmedOnvifEndpoint?.evidence ?: if (matchingOnvif.isNotEmpty()) "WS-Discovery ProbeMatch desde $ip" else onvifAttempts.joinToString("; ").take(300).ifBlank { "Sin respuesta WS-Discovery/SOAP" },
                    authRequired = if (onvifConfirmed) (confirmedOnvifEndpoint?.authRequired == true || onvifAttempts.any { it.contains("401") }) else null,
                    timestamp = now
                )

                // ---------- Propietario ----------
                val proprietaryOpen = openTcp.filter { it in PROPRIETARY_HINT_PORTS }
                val proprietaryFinding = FindingEntity(
                    sessionId = sessionId, deviceId = deviceId, protocol = ProtocolType.PROPRIETARY.name,
                    status = if (proprietaryOpen.isNotEmpty()) FindingStatus.INCONCLUSIVE.name else FindingStatus.NOT_TESTED.name,
                    endpoint = if (proprietaryOpen.isNotEmpty()) proprietaryOpen.joinToString(", ") { "$ip:$it" } else null,
                    detail = if (proprietaryOpen.isNotEmpty()) {
                        "Puertos abiertos frecuentes en servicios de cámara: ${proprietaryOpen.joinToString(", ")}. No se envió ningún protocolo propietario y no se identifica P2P; se requiere captura de tráfico para atribuirlos."
                    } else {
                        "No se probaron protocolos propietarios. La ausencia de RTSP/ONVIF no descarta un protocolo P2P propietario."
                    },
                    evidence = if (proprietaryOpen.isNotEmpty()) "Puertos abiertos: ${proprietaryOpen.joinToString(", ")}" else "Sin puertos propietarios convencionales abiertos",
                    authRequired = null,
                    timestamp = now
                )
                val findings = listOf(rtspFinding, onvifFinding, httpFinding, httpsFinding, proprietaryFinding)
                if (deviceDao.getById(deviceId)?.localIp != ip) {
                    error("La IP del dispositivo cambió durante el análisis; no se guardaron los hallazgos.")
                }
                findingDao.deleteForDevice(deviceId)
                findingDao.insertAll(findings)

                onProgress(AnalysisProgress("Consolidando identificación y confianza…", 0.88f))
                val brand = inferBrand(buildString {
                    append(httpBrandText).append(' ')
                    append(matchingOnvif.joinToString(" ") { "${it.scopes ?: ""} ${it.types ?: ""}" })
                    append(' ').append(onvifInfo?.manufacturer ?: "")
                })
                var score = 0
                if (rtspConfirmed) score += 35
                if (onvifConfirmed) score += 35
                if (httpConfirmed) score += 8
                if (httpsConfirmed) score += 5
                if (brand != null) score += 12
                if (onvifInfo?.manufacturer != null) score += 5
                if (openTcp.any { it in RTSP_PORTS }) score += 6
                if (openTcp.any { it in listOf(37777, 34567) }) score += 5
                if (device.bluetoothName?.trim()?.uppercase()?.startsWith("CAM") == true) score += 8
                score = min(100, score)
                val confidence = when {
                    score >= 70 -> ConfidenceLevel.CONFIRMED
                    score >= 35 -> ConfidenceLevel.PROBABLE
                    else -> ConfidenceLevel.INCONCLUSIVE
                }
                val type = when {
                    rtspConfirmed || onvifConfirmed -> DeviceType.IP_CAMERA
                    score >= 35 -> DeviceType.UNKNOWN_IP_CAMERA
                    else -> DeviceType.NETWORK_DEVICE
                }
                val evidenceLines = buildList {
                    if (device.bluetoothId != null) {
                        add("Perfil Bluetooth: ${device.bluetoothName ?: device.bluetoothId} (${device.bluetoothId})" + if (device.bluetoothName?.trim()?.uppercase()?.startsWith("CAM") == true) ". El nombre CAM_ es un indicio de modo configuración, no confirma cámara ni vídeo." else "")
                    }
                    add("Análisis local de $ip: TCP abiertos ${openTcp.joinToString(", ").ifBlank { "ninguno" }}")
                    if (rtspConfirmed) add("RTSP confirmado: ${rtspDetail}")
                    if (onvifConfirmed) add("ONVIF confirmado: ${confirmedOnvifEndpoint?.evidence ?: "WS-Discovery ProbeMatch desde $ip"}")
                    if (httpConfirmed) add("Interfaz HTTP confirmada: ${httpResponses.first().second.statusLine} en puerto ${httpResponses.first().first}" + (httpResponses.first().second.server?.let { ", Server: $it" } ?: ""))
                    if (httpsConfirmed) add("Interfaz HTTPS confirmada en puerto ${httpsResponses.first().first}")
                    if (brand != null) add("Fabricante inferido por banner/scope (no confirmado por el dispositivo): ${brand.name}")
                    proprietaryOpen.takeIf { it.isNotEmpty() }?.let { add("Puertos propietarios convencionales abiertos: ${it.joinToString(", ")} (servicio no identificado)") }
                }
                val authParts = mutableListOf<String>()
                if (rtspConfirmed) authParts.add("RTSP: ${if (rtspAuth) "requiere ${rtspScheme ?: "autenticación"}" else "sin reto en OPTIONS"}")
                if (onvifConfirmed) {
                    authParts.add(
                        "ONVIF: " + when {
                            confirmedOnvifEndpoint?.authWithCredentials == true -> "credenciales aceptadas"
                            confirmedOnvifEndpoint?.authWithCredentials == false -> "credenciales rechazadas"
                            confirmedOnvifEndpoint?.authRequired == true -> "requiere autenticación (sin credenciales)"
                            else -> "GetSystemDateAndTime sin autenticación"
                        }
                    )
                }
                if (httpConfirmed) authParts.add("HTTP: ${if (httpAuth) "requiere ${httpScheme ?: "autenticación"}" else "sin reto observado"}")
                val onvifManufacturer = onvifInfo?.manufacturer?.takeIf { it.isNotBlank() }
                val updated = device.copy(
                    deviceType = type.name,
                    macAddress = device.macAddress,
                    localIp = ip,
                    manufacturer = onvifManufacturer ?: device.manufacturer ?: brand?.name,
                    model = onvifInfo?.model ?: device.model,
                    firmware = onvifInfo?.firmware ?: device.firmware,
                    authStatus = authParts.joinToString("; ").ifBlank { device.authStatus },
                    lastSeen = now,
                    confidence = confidence.name,
                    confidenceScore = score,
                    evidence = evidenceLines.joinToString("\n"),
                    notes = device.notes
                )
                deviceDao.update(updated)

                val logs = mutableListOf<ObservationEntity>()
                logs.add(
                    ObservationEntity(
                        sessionId = sessionId, deviceId = deviceId, timestamp = now, category = "ANÁLISIS",
                        message = "Análisis de $ip completado: ${openTcp.size} puerto(s) TCP abierto(s); RTSP=${rtspFinding.status}; ONVIF=${onvifFinding.status}; HTTP=${httpFinding.status}; HTTPS=${httpsFinding.status}; confianza=${confidence.label} (${score}/100).",
                        confidence = ConfidenceLevel.CONFIRMED.name
                    )
                )
                if (rtspConfirmed) logs.add(ObservationEntity(sessionId = sessionId, deviceId = deviceId, timestamp = now, category = "RTSP", message = "RTSP confirmado en rtsp://$ip:$rtspPort/ · ${rtspDetail}", confidence = ConfidenceLevel.CONFIRMED.name))
                if (onvifConfirmed) logs.add(ObservationEntity(sessionId = sessionId, deviceId = deviceId, timestamp = now, category = "ONVIF", message = "ONVIF confirmado: ${confirmedOnvifEndpoint?.endpoint ?: "ws-discovery://$ip"} · ${confirmedOnvifEndpoint?.evidence ?: "ProbeMatch WS-Discovery"}", confidence = ConfidenceLevel.CONFIRMED.name))
                if (httpConfirmed) logs.add(ObservationEntity(sessionId = sessionId, deviceId = deviceId, timestamp = now, category = "HTTP", message = "Interfaz web HTTP confirmada: ${httpResponses.joinToString(", ") { it.first.toString() }}", confidence = ConfidenceLevel.CONFIRMED.name))
                if (!rtspConfirmed) logs.add(ObservationEntity(sessionId = sessionId, deviceId = deviceId, timestamp = now, category = "RTSP", message = "RTSP no detectado en las pruebas: ${rtspDetail}", confidence = FindingStatus.valueOf(rtspFinding.status).let { if (it == FindingStatus.INCONCLUSIVE) ConfidenceLevel.INCONCLUSIVE else ConfidenceLevel.NOT_DETECTED }.name))
                if (!onvifConfirmed) logs.add(ObservationEntity(sessionId = sessionId, deviceId = deviceId, timestamp = now, category = "ONVIF", message = "ONVIF no confirmado: ${onvifDetail}", confidence = if (onvifFinding.status == FindingStatus.INCONCLUSIVE.name) ConfidenceLevel.INCONCLUSIVE.name else ConfidenceLevel.NOT_DETECTED.name))
                observationDao.insertAll(logs)
                onProgress(AnalysisProgress("Análisis completado", 1.0f))
            }
        }
    }

    suspend fun saveGattRecords(
        sessionId: Long,
        deviceId: Long,
        address: String,
        records: List<GattCharacteristicData>,
        events: List<GattEventData> = emptyList(),
        warning: String? = null
    ) {
        val now = System.currentTimeMillis()
        gattDao.deleteForDevice(deviceId)
        gattEventDao.insertAll(
            events.map { e ->
                GattEventEntity(
                    sessionId = sessionId,
                    deviceId = deviceId,
                    address = address,
                    timestamp = e.timestamp,
                    type = e.type,
                    characteristicUuid = e.characteristicUuid,
                    value = e.value ?: e.detail,
                    detail = e.detail
                )
            }
        )
        gattDao.insertAll(
            records.map {
                GattRecordEntity(
                    sessionId = sessionId,
                    deviceId = deviceId,
                    address = address,
                    serviceUuid = it.serviceUuid,
                    characteristicUuid = it.characteristicUuid,
                    properties = it.properties,
                    readable = it.readable,
                    writable = it.writable,
                    notifiable = it.notifiable,
                    cccdPresent = it.cccdPresent,
                    value = it.value,
                    timestamp = now
                )
            }
        )
        observationDao.insert(
            ObservationEntity(
                sessionId = sessionId,
                deviceId = deviceId,
                timestamp = now,
                category = "GATT",
                message = "GATT enumerado para $address: ${records.size} característica(s) en ${records.map { it.serviceUuid }.distinct().size} servicio(s). Solo se leyeron características legibles; no se escribieron comandos." + (warning?.let { " Aviso: enumeración parcial o incompleta: $it" } ?: ""),
                confidence = ConfidenceLevel.CONFIRMED.name
            )
        )
    }

    suspend fun captureCloudSnapshot(
        sessionId: Long,
        deviceId: Long,
        scenario: CloudScenario,
        domainsRaw: String,
        note: String
    ): Result<Long> = runCatching {
        withContext(Dispatchers.IO) {
            val session = sessionDao.getById(sessionId) ?: error("La sesión no existe.")
            val device = deviceDao.getById(deviceId) ?: error("El dispositivo no existe.")
            val ip = device.localIp ?: error("El dispositivo necesita una IP local para capturar servicios locales.")
            val snapshot = LocalNetworkProvider.snapshot(context)
            if (!snapshot.isValid) error(snapshot.error ?: "No se pudo determinar la red local.")
            LocalNetworkProvider.localGatewayMismatch(ip, snapshot)?.let { error(it) }
            val capture = CloudProbe.capture(
                context = context,
                snapshot = snapshot,
                targetHost = ip,
                domainsRaw = domainsRaw,
                tcpPorts = settings.currentPorts(),
                timeoutMs = settings.tcpTimeoutMs.value
            )
            val now = System.currentTimeMillis()
            val snap = CloudSnapshotEntity(
                sessionId = sessionId,
                deviceId = deviceId,
                scenario = scenario.name,
                capturedAt = now,
                wifiSsid = snapshot.ssid,
                phoneIp = snapshot.phoneIp,
                gateway = snapshot.gateway,
                internetAvailable = capture.internetAvailable,
                dnsResultsJson = reportJson.encodeToString(capture.dnsResults),
                localServicesJson = reportJson.encodeToString(capture.localServices),
                localServicesSummary = capture.summary,
                rtspResponded = capture.rtspResponded,
                note = note.trim()
            )
            val id = cloudDao.insert(snap)
            sessionDao.update(
                session.copy(
                    wifiSsid = snapshot.ssid,
                    phoneIp = snapshot.phoneIp,
                    subnet = snapshot.subnetCidr
                )
            )
            val allSnaps = cloudDao.listByDevice(deviceId)
            val rtspFinding = findingDao.listByDevice(deviceId).firstOrNull { it.protocol == ProtocolType.RTSP.name }
            val rtspStatus = rtspFinding?.status?.let { ReportBuilder.statusKey(it) } ?: "not_tested"
            val cloudStatus = ReportBuilder.evaluateCloudStatus(allSnaps, rtspStatus)
            sessionDao.update(
                (sessionDao.getById(sessionId) ?: session).copy(cloudStatus = cloudStatus.name)
            )
            observationDao.insert(
                ObservationEntity(
                    sessionId = sessionId,
                    deviceId = deviceId,
                    timestamp = now,
                    category = "NUBE",
                    message = "Instantánea de escenario '${scenario.label}' capturada: ${capture.summary}. Escenario declarado por el usuario; el teléfono no observa el tráfico de la cámara. Estado de dependencia de nube: ${cloudStatus.label}.",
                    confidence = ConfidenceLevel.INCONCLUSIVE.name
                )
            )
            id
        }
    }

    suspend fun saveQrAnalysis(sessionId: Long, deviceId: Long?, raw: String, label: String? = null): Result<Long> = runCatching {
        withContext(Dispatchers.IO) {
            if (raw.isBlank()) error("El contenido QR está vacío.")
            val result = QrAnalyzer.analyze(raw)
            val now = System.currentTimeMillis()
            var targetId = deviceId
            val evidenceLine = "QR analizado: formato=${result.format}, confianza=${result.confidence}, hash=${result.sha256.take(12)}…, contenido redactado=${result.rawRedacted.take(200)}"
            if (targetId != null) {
                val device = deviceDao.getById(targetId) ?: error("El dispositivo seleccionado no existe.")
                val updated = device.copy(
                    manufacturer = device.manufacturer ?: result.manufacturer,
                    model = device.model ?: result.model,
                    deviceType = if (device.deviceType == DeviceType.BLE_DEVICE.name || device.deviceType == DeviceType.UNKNOWN.name) DeviceType.UNKNOWN_IP_CAMERA.name else device.deviceType,
                    evidence = if (device.evidence.contains(evidenceLine)) device.evidence else (device.evidence + "\n" + evidenceLine).trim(),
                    lastSeen = now
                )
                deviceDao.update(updated)
            } else {
                val baseName = result.model?.takeIf { it.isNotBlank() } ?: result.identifiers.firstOrNull()?.take(28) ?: "QR ${result.sha256.take(6)}"
                targetId = deviceDao.insert(
                    DeviceEntity(
                        sessionId = sessionId,
                        friendlyName = baseName,
                        deviceType = if (result.confidence == "HIGH") DeviceType.UNKNOWN_IP_CAMERA.name else DeviceType.UNKNOWN.name,
                        manufacturer = result.manufacturer,
                        model = result.model,
                        discoveryTimestamp = now,
                        lastSeen = now,
                        confidence = if (result.confidence == "HIGH") ConfidenceLevel.PROBABLE.name else ConfidenceLevel.INCONCLUSIVE.name,
                        confidenceScore = if (result.confidence == "HIGH") 30 else 10,
                        evidence = evidenceLine,
                        source = "QR"
                    )
                )
            }
            val qrId = qrDao.insert(
                QrAnalysisEntity(
                    sessionId = sessionId,
                    deviceId = targetId,
                    label = label?.trim()?.take(80)?.ifBlank { null },
                    format = result.format,
                    rawRedacted = result.rawRedacted,
                    fieldsJson = result.fieldsJson,
                    identifiersJson = result.identifiersJson,
                    model = result.model,
                    manufacturer = result.manufacturer,
                    confidence = result.confidence,
                    sha256 = result.sha256,
                    rawLength = result.rawLength,
                    timestamp = now
                )
            )
            observationDao.insert(
                ObservationEntity(
                    sessionId = sessionId,
                    deviceId = targetId,
                    timestamp = now,
                    category = "QR",
                    message = "QR analizado (${result.format}, confianza ${result.confidence}): ${result.rawRedacted.take(220)}. Los secretos se almacenan redactados.",
                    confidence = if (result.confidence == "HIGH") ConfidenceLevel.PROBABLE.name else ConfidenceLevel.INCONCLUSIVE.name
                )
            )
            qrId
        }
    }

    suspend fun captureWifiSnapshot(sessionId: Long, deviceId: Long?, note: String): Result<Long> = runCatching {
        withContext(Dispatchers.IO) {
            val scan = WifiAnalyzer.scanNetworks(context)
            val data = WifiAnalyzer.currentSnapshot(context, scan)
            val now = System.currentTimeMillis()
            val id = wifiDao.insert(
                WifiSnapshotEntity(
                    sessionId = sessionId,
                    deviceId = deviceId,
                    capturedAt = now,
                    ssid = data.ssid,
                    bssid = data.bssid,
                    ipAddress = data.ipAddress,
                    gateway = data.gateway,
                    subnet = data.subnet,
                    frequencyMhz = data.frequencyMhz,
                    rssi = data.rssi,
                    linkSpeedMbps = data.linkSpeedMbps,
                    internetAvailable = data.internetAvailable,
                    wifiConnected = data.wifiConnected,
                    networksJson = reportJson.encodeToString(data.networks),
                    possibleCameraApsJson = reportJson.encodeToString(data.possibleCameraAps),
                    note = note.trim()
                )
            )
            val session = sessionDao.getById(sessionId)
            if (session != null) {
                sessionDao.update(session.copy(wifiSsid = data.ssid ?: session.wifiSsid, phoneIp = data.ipAddress ?: session.phoneIp, subnet = data.subnet ?: session.subnet))
            }
            val aps = data.possibleCameraAps.joinToString(", ") { it.ssid }.ifBlank { "ninguno" }
            observationDao.insert(
                ObservationEntity(
                    sessionId = sessionId,
                    deviceId = deviceId,
                    timestamp = now,
                    category = "WIFI",
                    message = "Estado Wi-Fi registrado: SSID=${data.ssid ?: "no disponible"}, banda=${WifiAnalyzer.bandForFrequency(data.frequencyMhz)}, IP=${data.ipAddress ?: "—"}, internet=${if (data.internetAvailable) "sí" else "no"}, redes visibles=${data.networks.size}, posibles AP de cámara=$aps. ${data.error ?: ""}".trim(),
                    confidence = ConfidenceLevel.CONFIRMED.name
                )
            )
            id
        }
    }

    suspend fun runAdvancedNetworkScan(sessionId: Long, deviceId: Long?): Result<Int> = networkMutex.withLock {
        runCatching {
            withContext(Dispatchers.IO) {
                val snapshot = LocalNetworkProvider.snapshot(context)
                if (!snapshot.isValid) error(snapshot.error ?: "No se pudo determinar la red local.")
                val device = deviceId?.let { deviceDao.getById(it) }
                val now = System.currentTimeMillis()
                val lock = acquireMulticastLock()
                val ssdp = try { SsdpProbe.discover(snapshot.phoneIp, 2200) } catch (_: Exception) { emptyList() }
                val mdns = try { MdnsProbe.discover(snapshot.phoneIp, 2200) } catch (_: Exception) { emptyList() }
                val onvif = try { OnvifProbe.discover(snapshot.phoneIp, 2200) } catch (_: Exception) { emptyList() }
                releaseMulticastLock(lock)
                listOf("SSDP", "MDNS", "ONVIF", "MQTT", "WEBSOCKET").forEach { networkServiceDao.deleteBySource(sessionId, it) }
                val services = mutableListOf<NetworkServiceEntity>()
                ssdp.forEach { s ->
                    val host = s.sourceIp
                    val linkedId = deviceDao.findByIp(sessionId, host)?.id ?: device?.let { d -> d.id.takeIf { d.localIp == host } }
                    val port = runCatching { URL(s.location ?: "").port }.getOrNull()?.takeIf { it > 0 } ?: 1900
                    val protocol = if (!s.deviceType.isNullOrBlank() || !s.friendlyName.isNullOrBlank()) "UPNP" else "SSDP"
                    services.add(
                        NetworkServiceEntity(
                            sessionId = sessionId,
                            deviceId = linkedId,
                            timestamp = now,
                            source = "SSDP",
                            protocol = protocol,
                            name = s.friendlyName ?: s.st ?: "Servicio SSDP",
                            host = host,
                            port = port,
                            details = listOfNotNull(
                                s.st?.let { "ST=$it" }, s.usn?.let { "USN=$it" }, s.server?.let { "SERVER=$it" },
                                s.location?.let { "LOCATION=${QrAnalyzer.sanitizeUrl(it)}" }, s.manufacturer?.let { "Fabricante=$it" },
                                s.modelName?.let { "Modelo=$it" }, s.deviceType?.let { "Tipo=$it" }
                            ).joinToString("; "),
                            confidence = "DETECTED"
                        )
                    )
                }
                mdns.forEach { m ->
                    val host = m.addresses.firstOrNull() ?: m.host
                    val linkedId = host?.let { deviceDao.findByIp(sessionId, it)?.id } ?: device?.let { d -> d.id.takeIf { d.localIp == host } }
                    services.add(
                        NetworkServiceEntity(
                            sessionId = sessionId,
                            deviceId = linkedId,
                            timestamp = now,
                            source = "MDNS",
                            protocol = "MDNS",
                            name = m.instance,
                            host = host,
                            port = m.port,
                            details = "Tipo=${m.serviceType}; host=${m.host ?: "—"}; direcciones=${m.addresses.joinToString(", ").ifBlank { "—" }}; TXT=${m.txt ?: "—"}",
                            confidence = "DETECTED"
                        )
                    )
                }
                onvif.forEach { o ->
                    val host = o.sourceIp
                    val linkedId = deviceDao.findByIp(sessionId, host)?.id ?: device?.let { d -> d.id.takeIf { d.localIp == host } }
                    val xaddr = o.xaddrs.firstOrNull()
                    val port = xaddr?.let { runCatching { URL(it).port }.getOrNull() }?.takeIf { it > 0 } ?: 80
                    services.add(
                        NetworkServiceEntity(
                            sessionId = sessionId,
                            deviceId = linkedId,
                            timestamp = now,
                            source = "ONVIF",
                            protocol = "ONVIF",
                            name = o.scopes?.take(120)?.ifBlank { null } ?: "Dispositivo ONVIF",
                            host = host,
                            port = port,
                            details = "XAddr=${xaddr?.let { QrAnalyzer.sanitizeUrl(it) } ?: "—"}; Types=${o.types ?: "—"}; Scopes=${o.scopes?.take(260) ?: "—"}",
                            confidence = "DETECTED"
                        )
                    )
                }

                var mqttStatus = "NOT_TESTED"
                var mqttDetail = "No hay dispositivo seleccionado con IP local."
                var wsStatus = "NOT_TESTED"
                var wsDetail = "No hay dispositivo seleccionado con IP local."
                val selectedIp = device?.localIp
                if (selectedIp != null && LocalNetworkProvider.localGatewayMismatch(selectedIp, snapshot) == null) {
                    val ip = selectedIp
                    val mqttResults = listOf(1883, 8883).map { port -> port to MqttProbe.probe(ip, port, 1600) }
                    mqttDetail = mqttResults.joinToString("; ") { (port, r) -> "$port: ${r.detail}" }
                    val mqttConfirmed = mqttResults.firstOrNull { it.second.brokerConfirmed }
                    mqttStatus = when {
                        mqttConfirmed != null -> "CONFIRMED"
                        mqttResults.any { it.second.responded } -> "INCONCLUSIVE"
                        else -> "NOT_DETECTED"
                    }
                    if (mqttConfirmed != null) {
                        services.add(
                            NetworkServiceEntity(
                                sessionId = sessionId, deviceId = device.id, timestamp = now, source = "MQTT", protocol = "MQTT",
                                name = "Broker MQTT", host = ip, port = mqttConfirmed.first, details = mqttConfirmed.second.detail, confidence = "CONFIRMED"
                            )
                        )
                    }
                    val openTcp = portDao.listByDevice(device.id).filter { it.transport == "TCP" && it.state == "OPEN" }.map { it.port }.toSet()
                    val wsPorts = (openTcp.filter { it !in HTTPS_PORTS }.ifEmpty { setOf(80, 8080, 8000, 8899, 5000, 5001) }).take(6).sorted()
                    val wsAttempts = mutableListOf<String>()
                    var wsConfirmed: Pair<Int, WebSocketProbeResult>? = null
                    var wsInconclusive = false
                    outer@ for (port in wsPorts) {
                        for (path in listOf("/", "/ws")) {
                            val r = WebSocketProbe.probe(ip, port, path, 1400)
                            wsAttempts.add("$port$path: ${r.detail}")
                            if (r.upgraded) { wsConfirmed = port to r; break@outer }
                            if (r.responded && (r.statusCode == 400 || r.statusCode == 426 || r.detail.contains("WebSocket", true) && r.statusCode != 404)) wsInconclusive = true
                        }
                    }
                    wsStatus = when {
                        wsConfirmed != null -> "CONFIRMED"
                        wsInconclusive -> "INCONCLUSIVE"
                        wsPorts.isEmpty() -> "NOT_TESTED"
                        else -> "NOT_DETECTED"
                    }
                    wsDetail = wsAttempts.joinToString("; ").take(700)
                    if (wsConfirmed != null) {
                        services.add(
                            NetworkServiceEntity(
                                sessionId = sessionId, deviceId = device.id, timestamp = now, source = "WEBSOCKET", protocol = "WEBSOCKET",
                                name = "WebSocket", host = ip, port = wsConfirmed.first, details = wsConfirmed.second.detail, confidence = "CONFIRMED"
                            )
                        )
                    }
                    findingDao.deleteByProtocol(device.id, "MQTT")
                    findingDao.deleteByProtocol(device.id, "WEBSOCKET")
                    findingDao.insertAll(
                        listOf(
                            FindingEntity(
                                sessionId = sessionId, deviceId = device.id, protocol = "MQTT",
                                status = when (mqttStatus) { "CONFIRMED" -> "CONFIRMED"; "INCONCLUSIVE" -> "INCONCLUSIVE"; else -> "NOT_DETECTED" },
                                endpoint = mqttConfirmed?.let { "mqtt://$ip:${it.first}" },
                                detail = "Sondeo MQTT CONNECT/CONNACK sin credenciales: $mqttDetail",
                                evidence = mqttDetail.take(300), authRequired = null, timestamp = now
                            ),
                            FindingEntity(
                                sessionId = sessionId, deviceId = device.id, protocol = "WEBSOCKET",
                                status = when (wsStatus) { "CONFIRMED" -> "CONFIRMED"; "INCONCLUSIVE" -> "INCONCLUSIVE"; "NOT_DETECTED" -> "NOT_DETECTED"; else -> "NOT_TESTED" },
                                endpoint = wsConfirmed?.let { "ws://$ip:${it.first}/" },
                                detail = "Handshake WebSocket en puertos HTTP abiertos: $wsDetail",
                                evidence = wsDetail.take(300), authRequired = null, timestamp = now
                            )
                        )
                    )
                }
                if (services.isNotEmpty()) networkServiceDao.insertAll(services)
                observationDao.insert(
                    ObservationEntity(
                        sessionId = sessionId,
                        deviceId = device?.id,
                        timestamp = now,
                        category = "RED_AVANZADA",
                        message = "Descubrimiento avanzado: SSDP/UPnP=${ssdp.size}, mDNS=${mdns.size}, ONVIF=${onvif.size}, MQTT=$mqttStatus, WebSocket=$wsStatus. Servicios guardados: ${services.size}.",
                        confidence = ConfidenceLevel.CONFIRMED.name
                    )
                )
                services.size
            }
        }
    }

    suspend fun analyzeVideo(
        sessionId: Long,
        deviceId: Long,
        credentials: OnvifCredentials? = null,
        onProgress: (AnalysisProgress) -> Unit = {}
    ): Result<Unit> = analysisMutex.withLock {
        runCatching {
            withContext(Dispatchers.IO) {
                val device = deviceDao.getById(deviceId) ?: error("El dispositivo no existe.")
                val ip = device.localIp ?: error("El dispositivo no tiene IP local. Edítalo o analiza primero su red.")
                val snapshot = LocalNetworkProvider.snapshot(context)
                if (!snapshot.isValid) error(snapshot.error ?: "No se pudo determinar la red local.")
                LocalNetworkProvider.localGatewayMismatch(ip, snapshot)?.let { error(it) }
                val now = System.currentTimeMillis()
                onProgress(AnalysisProgress("Comprobando puertos para vídeo…", 0.08f))
                var ports = portDao.listByDevice(deviceId)
                if (ports.isEmpty()) {
                    val timeout = settings.tcpTimeoutMs.value
                    val list = settings.currentPorts().ifEmpty { PortListParser.DEFAULT_TCP_PORTS }
                    val outcomes = PortScanner.scanTcp(ip, list, timeout, concurrency = 24)
                    portDao.deleteForDevice(deviceId)
                    portDao.insertAll(
                        outcomes.map {
                            PortResultEntity(
                                sessionId = sessionId, deviceId = deviceId, host = ip, port = it.port, transport = "TCP",
                                state = it.state.name, responseTimeMs = it.responseTimeMs, detail = it.detail, timestamp = now
                            )
                        }
                    )
                    ports = portDao.listByDevice(deviceId)
                }
                val openTcp = ports.filter { it.transport == "TCP" && it.state == "OPEN" }.map { it.port }.toSet()

                onProgress(AnalysisProgress("RTSP y SDP…", 0.25f))
                var rtsp: RtspProbeResult? = null
                var describe: RtspProbeResult? = null
                var rtspPort: Int? = null
                val rtspAttempts = mutableListOf<String>()
                for (port in openTcp.filter { it in RTSP_PORTS }.sorted()) {
                    val options = RtspProbe.probe(ip, port, "OPTIONS", timeoutMs = 1600)
                    if (options.responded) {
                        rtsp = options
                        rtspPort = port
                        if (options.statusCode == 200) describe = RtspProbe.probe(ip, port, "DESCRIBE", timeoutMs = 1900)
                        break
                    } else rtspAttempts.add("$port: ${options.error ?: "sin respuesta"}")
                }
                val sdp = describe ?: rtsp
                val rtspStatus = when {
                    rtsp == null -> "NOT_DETECTED"
                    describe?.statusCode == 200 && describe.hasVideoMedia -> "CONFIRMED"
                    describe?.authRequired == true || rtsp.authRequired -> "AUTH_REQUIRED"
                    rtsp.statusCode == 200 -> "PROBABLE"
                    else -> "PROBABLE"
                }
                val rtspUrl = rtspPort?.let { "rtsp://$ip:$it/" }
                val rtspDetail = when {
                    rtsp == null -> if (openTcp.any { it in RTSP_PORTS }) "Puertos RTSP abiertos sin respuesta RTSP: ${rtspAttempts.joinToString("; ")}" else "No hay puertos RTSP abiertos entre los analizados."
                    else -> "OPTIONS: ${rtsp.statusLine}; DESCRIBE: ${describe?.statusLine ?: "no realizado"}; SDP vídeo=${describe?.hasVideoMedia == true}; códecs vídeo=${sdp?.videoCodecs.orEmpty().joinToString(", ").ifBlank { "no detectados"}}; audio=${sdp?.audioCodecs.orEmpty().joinToString(", ").ifBlank { "no detectado"}}; resolución=${sdp?.resolution ?: "no detectada"}."
                }

                onProgress(AnalysisProgress("ONVIF Media…", 0.45f))
                var onvifStatus = "NOT_TESTED"
                var onvifUri: String? = null
                var onvifDetail = "No hay endpoint ONVIF confirmado; ejecuta primero el análisis de protocolos."
                val onvifFinding = findingDao.listByDevice(deviceId).firstOrNull { it.protocol == "ONVIF" && it.status == "CONFIRMED" && it.endpoint?.startsWith("http") == true }
                if (onvifFinding?.endpoint != null) {
                    val media = try { OnvifProbe.queryMediaStream(onvifFinding.endpoint, credentials, 2600) } catch (e: Exception) {
                        com.camprobe.diagnostic.scanner.OnvifMediaResult("INCONCLUSIVE", null, emptyList(), "Error consultando Media: ${e.message ?: "desconocido"}")
                    }
                    onvifStatus = media.status
                    onvifUri = media.streamUri
                    onvifDetail = media.detail + if (media.profiles.isNotEmpty()) " Perfiles: ${media.profiles.joinToString(", ")}" else ""
                }

                onProgress(AnalysisProgress("HLS, HTTP y WebRTC…", 0.62f))
                val httpPorts = openTcp.filter { it !in HTTPS_PORTS }.sorted()
                val httpResponses = mutableListOf<Pair<Int, HttpProbeResult>>()
                for (port in httpPorts.take(8)) {
                    val r = HttpProbe.probeHttp(ip, port, 1700)
                    if (r.responded) httpResponses.add(port to r)
                }
                val hlsCandidates = mutableListOf<String>()
                httpResponses.forEach { (port, r) ->
                    r.hlsUrls.forEach { u ->
                        val abs = if (u.startsWith("http://", true) || u.startsWith("https://", true)) u else "http://$ip:$port/${u.trimStart('/')}"
                        hlsCandidates.add(abs)
                    }
                }
                if (hlsCandidates.isEmpty()) {
                    httpPorts.take(2).forEach { port ->
                        listOf("/index.m3u8", "/hls/index.m3u8", "/live.m3u8").forEach { path -> hlsCandidates.add("http://$ip:$port$path") }
                    }
                }
                var hlsResult: com.camprobe.diagnostic.scanner.HlsResult? = null
                var hlsUrl: String? = null
                for (candidate in hlsCandidates.distinct().take(8)) {
                    val r = HlsProbe.probe(candidate, 2200)
                    if (r.confirmed) { hlsResult = r; hlsUrl = candidate; break }
                }
                val hlsStatus = when {
                    hlsResult?.confirmed == true -> "CONFIRMED"
                    hlsCandidates.isEmpty() -> "NOT_TESTED"
                    else -> "NOT_DETECTED"
                }
                val httpVideoConfirmed = httpResponses.any { (_, r) ->
                    val ct = r.contentType.orEmpty()
                    ct.startsWith("video/", true) || ct.startsWith("multipart/x-mixed-replace", true)
                }
                val httpVideoHint = httpResponses.any { it.second.videoHint }
                val httpVideoStatus = when {
                    httpVideoConfirmed -> "CONFIRMED"
                    httpVideoHint -> "INCONCLUSIVE"
                    httpResponses.isEmpty() -> "NOT_TESTED"
                    else -> "NOT_DETECTED"
                }
                val webrtcHint = httpResponses.any { it.second.webrtcHint }
                val webrtcStatus = if (webrtcHint) "INCONCLUSIVE" else "NOT_TESTED"
                val webrtcDetail = if (webrtcHint) "La web menciona WebRTC/RTCPeerConnection, pero no se completó señalización ni se recibió vídeo WebRTC; se requiere captura de la app oficial." else "No se probó señalización WebRTC; se requiere captura autorizada de la app oficial."
                val proprietary = findingDao.listByDevice(deviceId).firstOrNull { it.protocol == "PROPRIETARY" }
                val p2pStatus = if (proprietary?.status == "INCONCLUSIVE") "INCONCLUSIVE" else "NOT_TESTED"
                val p2pDetail = if (proprietary?.status == "INCONCLUSIVE") "Puertos propietarios abiertos (${proprietary.endpoint ?: "—"}); no se identifica protocolo P2P concreto." else "No identificado; se requiere captura de tráfico de la app oficial."

                val videoConfirmed = hlsStatus == "CONFIRMED" || httpVideoStatus == "CONFIRMED" || onvifStatus == "CONFIRMED" || (rtspStatus == "CONFIRMED" && describe?.hasVideoMedia == true)
                val verdict = when {
                    videoConfirmed -> "LOCAL_VIDEO_CONFIRMED"
                    rtspStatus == "AUTH_REQUIRED" || onvifStatus == "AUTH_REQUIRED" -> "AUTH_REQUIRED"
                    rtspStatus == "PROBABLE" || httpVideoStatus == "INCONCLUSIVE" -> "LOCAL_VIDEO_PROBABLE"
                    else -> "INDETERMINATE"
                }
                val detail = buildString {
                    append("RTSP=$rtspStatus ($rtspDetail). ONVIF Media=$onvifStatus ($onvifDetail). HLS=$hlsStatus. HTTP vídeo=$httpVideoStatus. WebRTC=$webrtcStatus. P2P=$p2pStatus. ")
                    append(if (verdict == "LOCAL_VIDEO_CONFIRMED") "Se confirmó al menos una fuente de vídeo local; no se descargó ni reprodujo el flujo completo en esta prueba." else "No se confirmó una fuente de vídeo local completa; no equivale a que no exista.")
                }
                videoDao.insert(
                    VideoAnalysisEntity(
                        sessionId = sessionId, deviceId = deviceId, timestamp = now,
                        rtspStatus = rtspStatus, rtspUrl = rtspUrl,
                        sdpVideoCodecs = sdp?.videoCodecs.orEmpty().joinToString(", "),
                        sdpAudioCodecs = sdp?.audioCodecs.orEmpty().joinToString(", "),
                        resolution = sdp?.resolution,
                        onvifMediaStatus = onvifStatus,
                        onvifStreamUri = onvifUri?.let { QrAnalyzer.sanitizeUrl(it) },
                        hlsStatus = hlsStatus, hlsUrl = hlsUrl?.let { QrAnalyzer.sanitizeUrl(it) },
                        hlsResolution = hlsResult?.resolution, hlsCodecs = hlsResult?.codecs,
                        httpVideoStatus = httpVideoStatus, webrtcStatus = webrtcStatus, p2pStatus = p2pStatus,
                        verdict = verdict, detail = detail
                    )
                )
                val videoFindings = listOf(
                    FindingEntity(sessionId = sessionId, deviceId = deviceId, protocol = "HLS", status = videoToFinding(hlsStatus), endpoint = hlsUrl?.let { QrAnalyzer.sanitizeUrl(it) }, detail = "HLS: " + (hlsResult?.let { "lista #EXTM3U confirmada; resolución=${it.resolution ?: "?"}; códecs=${it.codecs ?: "?"}; segmentos=${it.segments}; cifrado=${it.encrypted}; audio=${it.audio}" } ?: "sin lista HLS confirmada"), evidence = "GET de lista HLS", timestamp = now),
                    FindingEntity(sessionId = sessionId, deviceId = deviceId, protocol = "ONVIF_MEDIA", status = videoToFinding(onvifStatus), endpoint = onvifUri?.let { QrAnalyzer.sanitizeUrl(it) }, detail = onvifDetail, evidence = "GetCapabilities/GetProfiles/GetStreamUri", timestamp = now),
                    FindingEntity(sessionId = sessionId, deviceId = deviceId, protocol = "HTTP_VIDEO", status = videoToFinding(httpVideoStatus), endpoint = httpResponses.firstOrNull()?.let { "http://$ip:${it.first}/" }, detail = "Content-Type de vídeo: ${httpResponses.mapNotNull { it.second.contentType }.joinToString(", ").ifBlank { "no detectado" }}; etiqueta <video>: $httpVideoHint", evidence = "Inspección de cabeceras/HTML HTTP", timestamp = now),
                    FindingEntity(sessionId = sessionId, deviceId = deviceId, protocol = "WEBRTC", status = videoToFinding(webrtcStatus), detail = webrtcDetail, evidence = "Indicios en HTML/HTTP; sin señalización WebRTC completada", timestamp = now),
                    FindingEntity(sessionId = sessionId, deviceId = deviceId, protocol = "P2P", status = videoToFinding(p2pStatus), detail = p2pDetail, evidence = "Puertos propietarios abiertos; sin captura de tráfico", timestamp = now),
                    FindingEntity(sessionId = sessionId, deviceId = deviceId, protocol = "RTP", status = if (rtspStatus == "CONFIRMED" && describe?.hasVideoMedia == true) "PROBABLE" else "NOT_TESTED", endpoint = rtspUrl, detail = "RTP/RTCP se deduce del SDP RTSP (vídeo=${describe?.hasVideoMedia == true}, códecs=${sdp?.videoCodecs.orEmpty().joinToString(", ").ifBlank { "?" }}); no se recibió ni analizó un flujo RTP.", evidence = "SDP de DESCRIBE", timestamp = now)
                )
                listOf("HLS", "ONVIF_MEDIA", "HTTP_VIDEO", "WEBRTC", "P2P", "RTP").forEach { findingDao.deleteByProtocol(deviceId, it) }
                findingDao.insertAll(videoFindings)
                observationDao.insert(
                    ObservationEntity(
                        sessionId = sessionId, deviceId = deviceId, timestamp = now, category = "VÍDEO",
                        message = "Análisis de vídeo: veredicto=$verdict. RTSP=$rtspStatus, ONVIF Media=$onvifStatus, HLS=$hlsStatus, HTTP vídeo=$httpVideoStatus, WebRTC=$webrtcStatus, P2P=$p2pStatus.",
                        confidence = if (verdict == "LOCAL_VIDEO_CONFIRMED") ConfidenceLevel.CONFIRMED.name else ConfidenceLevel.INCONCLUSIVE.name
                    )
                )
                onProgress(AnalysisProgress("Análisis de vídeo completado", 1.0f))
            }
        }
    }

    private fun videoToFinding(status: String): String = when (status) {
        "CONFIRMED" -> "CONFIRMED"
        "PROBABLE" -> "PROBABLE"
        "AUTH_REQUIRED" -> "INCONCLUSIVE"
        "INCONCLUSIVE", "INDETERMINATE" -> "INCONCLUSIVE"
        "NOT_DETECTED" -> "NOT_DETECTED"
        else -> "NOT_TESTED"
    }

    suspend fun runConnectivityScenario(
        sessionId: Long,
        deviceId: Long,
        scenario: ConnectivityScenario,
        note: String
    ): Result<Long> = runCatching {
        withContext(Dispatchers.IO) {
            val device = deviceDao.getById(deviceId) ?: error("El dispositivo no existe.")
            val ip = device.localIp ?: error("El dispositivo no tiene IP local.")
            val now = System.currentTimeMillis()
            val snapshot = LocalNetworkProvider.snapshot(context)
            val internet = CloudProbe.isInternetValidated(context)
            var cameraDetected = false
            var servicesSummary = ""
            var rtspResponded = false
            var videoAvailability = "NOT_VERIFIED"
            var internetDependency = "UNKNOWN"
            var errors = ""
            if (scenario == ConnectivityScenario.C || !snapshot.wifiConnected || snapshot.phoneIp == null) {
                errors = snapshot.error ?: "El teléfono no está conectado a una red Wi-Fi/Ethernet local (p. ej. datos móviles). No se pueden comprobar servicios locales."
                internetDependency = if (scenario == ConnectivityScenario.C) "NOT_APPLICABLE_PHONE_NOT_LOCAL" else "UNKNOWN"
            } else {
                val mismatch = LocalNetworkProvider.localGatewayMismatch(ip, snapshot)
                if (mismatch != null) {
                    errors = mismatch
                } else {
                    val capture = CloudProbe.capture(context, snapshot, ip, "", settings.currentPorts(), settings.tcpTimeoutMs.value)
                    servicesSummary = capture.summary
                    rtspResponded = capture.rtspResponded
                    cameraDetected = capture.rtspResponded || capture.localServices.any { it.state == "OPEN" }
                    val rtspFinding = findingDao.listByDevice(deviceId).firstOrNull { it.protocol == "RTSP" }
                    val video = videoDao.latestByDevice(deviceId)
                    videoAvailability = when {
                        capture.rtspResponded && rtspFinding?.status == "CONFIRMED" -> "CONFIRMED_LOCAL"
                        video?.verdict == "LOCAL_VIDEO_CONFIRMED" && capture.rtspResponded -> "CONFIRMED_LOCAL"
                        video?.verdict == "LOCAL_VIDEO_CONFIRMED" -> "ANALYSIS_CONFIRMED_NOT_RETESTED"
                        cameraDetected -> "DEVICE_REACHABLE_VIDEO_NOT_VERIFIED"
                        else -> "NOT_VERIFIED"
                    }
                    internetDependency = when {
                        scenario == ConnectivityScenario.B && videoAvailability == "CONFIRMED_LOCAL" -> "LOCAL_PATH_RESPONDS_WITHOUT_INTERNET_DECLARED"
                        scenario == ConnectivityScenario.B -> "INCONCLUSIVE_REQUIRES_CAPTURE"
                        else -> "REQUIRES_EXTERNAL_CAPTURE"
                    }
                }
            }
            val id = connectivityDao.insert(
                ConnectivityScenarioEntity(
                    sessionId = sessionId, deviceId = deviceId, scenario = scenario.code, capturedAt = now,
                    cameraDetected = cameraDetected, cameraIp = ip, phoneWifi = snapshot.wifiConnected,
                    internetAvailable = internet, servicesSummary = servicesSummary, rtspResponded = rtspResponded,
                    videoAvailability = videoAvailability, internetDependency = internetDependency,
                    errors = errors, note = note.trim()
                )
            )
            observationDao.insert(
                ObservationEntity(
                    sessionId = sessionId, deviceId = deviceId, timestamp = now, category = "CONECTIVIDAD",
                    message = "Escenario ${scenario.code}: cámara detectada=${if (cameraDetected) "sí" else "no"}, vídeo=$videoAvailability, internet=${if (internet) "sí" else "no"}, dependencia=$internetDependency. ${errors.take(180)}",
                    confidence = ConfidenceLevel.INCONCLUSIVE.name
                )
            )
            id
        }
    }

    suspend fun compareDevices(sessionId: Long, deviceAId: Long, deviceBId: Long): Result<ComparisonEntity> = runCatching {
        withContext(Dispatchers.IO) {
            val a = deviceDao.getById(deviceAId) ?: error("El dispositivo A no existe.")
            val b = deviceDao.getById(deviceBId) ?: error("El dispositivo B no existe.")
            val result = DeviceComparator.compare(
                a = a, b = b,
                qrA = qrDao.listByDevice(a.id), qrB = qrDao.listByDevice(b.id),
                gattA = gattDao.listByDevice(a.id), gattB = gattDao.listByDevice(b.id),
                findingsA = findingDao.listByDevice(a.id), findingsB = findingDao.listByDevice(b.id),
                openPortsA = portDao.listByDevice(a.id).filter { it.transport == "TCP" && it.state == "OPEN" }.map { it.port }.toSet(),
                openPortsB = portDao.listByDevice(b.id).filter { it.transport == "TCP" && it.state == "OPEN" }.map { it.port }.toSet()
            )
            val entity = ComparisonEntity(
                sessionId = sessionId, deviceAId = a.id, deviceBId = b.id, timestamp = System.currentTimeMillis(),
                score = result.score, verdict = result.verdict, signalsJson = result.signalsJson, details = result.summary
            )
            val id = comparisonDao.insert(entity)
            observationDao.insert(
                ObservationEntity(
                    sessionId = sessionId, deviceId = a.id, timestamp = System.currentTimeMillis(), category = "COMPARACIÓN",
                    message = "Comparación ${a.friendlyName} vs ${b.friendlyName}: ${result.verdictLabel} (${result.score}/100). ${result.summary}",
                    confidence = if (result.verdict == "SAME_FAMILY_PROBABLE") ConfidenceLevel.PROBABLE.name else ConfidenceLevel.INCONCLUSIVE.name
                )
            )
            entity.copy(id = id)
        }
    }

    suspend fun buildReport(sessionId: Long, deviceId: Long?): Result<DiagnosticReport> = runCatching {
        withContext(Dispatchers.IO) {
            val session = sessionDao.getById(sessionId) ?: error("La sesión no existe.")
            val device = deviceId?.let { deviceDao.getById(it) }
            val ble = device?.bluetoothId?.let { bleDao.find(sessionId, it) }
            DiagnosticReportBuilderAdapter.build(
                session = session,
                device = device,
                ble = ble,
                ports = portDao.listBySession(sessionId),
                findings = findingDao.listBySession(sessionId),
                gatt = db.gattDao().listBySession(sessionId),
                snapshots = cloudDao.listBySession(sessionId),
                observations = observationDao.listBySession(sessionId),
                qr = qrDao.listBySession(sessionId),
                wifi = wifiDao.listBySession(sessionId),
                services = networkServiceDao.listBySession(sessionId),
                videos = videoDao.listBySession(sessionId),
                connectivity = connectivityDao.listBySession(sessionId),
                comparisons = comparisonDao.listBySession(sessionId),
                allDevices = deviceDao.listAll(),
                version = BuildConfig.VERSION_NAME
            )
        }
    }

    private fun acquireMulticastLock(): WifiManager.MulticastLock? {
        return try {
            val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
            wifi?.createMulticastLock("camprobe-multicast")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun releaseMulticastLock(lock: WifiManager.MulticastLock?) {
        try {
            if (lock?.isHeld == true) lock.release()
        } catch (_: Exception) {
        }
    }

    private fun urlHost(url: String): String? = try {
        URL(url).host
    } catch (_: Exception) {
        null
    }

    private data class Brand(val name: String)

    private fun inferBrand(text: String): Brand? {
        if (text.isBlank()) return null
        val patterns = listOf(
            "Hikvision" to "Hikvision",
            "Dahua" to "Dahua",
            "Axis" to "Axis",
            "TP-Link" to "TP-Link",
            "TPLink" to "TP-Link",
            "Xiongmai" to "Xiongmai",
            "Tuya" to "Tuya",
            "Reolink" to "Reolink",
            "Amcrest" to "Amcrest",
            "Foscam" to "Foscam",
            "Vstarcam" to "Vstarcam",
            "Vivotek" to "Vivotek",
            "Bosch" to "Bosch",
            "Honeywell" to "Honeywell",
            "Xiaomi" to "Xiaomi",
            "Wyze" to "Wyze",
            "Yi IoT" to "Yi IoT",
            "YIIoT" to "Yi IoT"
        )
        val lower = text.lowercase()
        for ((needle, brand) in patterns) {
            val escaped = Regex.escape(needle.lowercase())
            if (Regex("(^|[^a-z0-9])$escaped([^a-z0-9]|$)").containsMatchIn(lower)) return Brand(brand)
        }
        return null
    }

    companion object {
        val RTSP_PORTS = setOf(554, 8554, 10554, 15554)
        val HTTPS_PORTS = setOf(443, 8443, 9443)
        val ONVIF_HTTP_PORTS = setOf(80, 8080, 8000, 8899, 5000, 5001)
        val CAMERA_HINT_PORTS = setOf(554, 8554, 10554, 15554, 37777, 34567)
        val PROPRIETARY_HINT_PORTS = setOf(37777, 34567, 8899)
    }
}

/** Adaptador para inyectar la versión de la app sin acoplar el builder puro a Android. */
private object DiagnosticReportBuilderAdapter {
    fun build(
        session: SessionEntity,
        device: DeviceEntity?,
        ble: BleObservationEntity?,
        ports: List<PortResultEntity>,
        findings: List<FindingEntity>,
        gatt: List<GattRecordEntity>,
        snapshots: List<CloudSnapshotEntity>,
        observations: List<ObservationEntity>,
        qr: List<QrAnalysisEntity>,
        wifi: List<WifiSnapshotEntity>,
        services: List<NetworkServiceEntity>,
        videos: List<VideoAnalysisEntity>,
        connectivity: List<ConnectivityScenarioEntity>,
        comparisons: List<ComparisonEntity>,
        allDevices: List<DeviceEntity>,
        version: String
    ): DiagnosticReport = ReportBuilder.build(
        session = session,
        device = device,
        bleObservation = ble,
        ports = ports,
        findings = findings,
        gatt = gatt,
        snapshots = snapshots,
        observations = observations,
        appVersion = version,
        qr = qr,
        wifi = wifi,
        services = services,
        videos = videos,
        connectivity = connectivity,
        comparisons = comparisons,
        allDevices = allDevices
    )
}
