package com.camprobe.diagnostic.report

import com.camprobe.diagnostic.data.local.BleObservationEntity
import com.camprobe.diagnostic.data.local.CloudSnapshotEntity
import com.camprobe.diagnostic.data.local.ComparisonEntity
import com.camprobe.diagnostic.data.local.ConnectivityScenarioEntity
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
import com.camprobe.diagnostic.domain.model.CloudDependencyStatus
import com.camprobe.diagnostic.domain.model.CloudScenario
import com.camprobe.diagnostic.domain.model.ConfidenceLevel
import com.camprobe.diagnostic.domain.model.ConnectivityScenario
import com.camprobe.diagnostic.domain.model.DeviceType
import com.camprobe.diagnostic.domain.model.FindingStatus
import com.camprobe.diagnostic.domain.model.PortState
import com.camprobe.diagnostic.scanner.CloudPortCheck
import com.camprobe.diagnostic.scanner.ComparisonSignal
import com.camprobe.diagnostic.scanner.QrField
import com.camprobe.diagnostic.scanner.WifiAnalyzer
import com.camprobe.diagnostic.scanner.WifiNetworkInfo
import com.camprobe.diagnostic.scanner.DnsObservation
import com.camprobe.diagnostic.util.Formatters
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

object ReportBuilder {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val commonLimitations = listOf(
        "Android no permite la captura pasiva del tráfico de otros dispositivos de la red. Este informe no contiene tráfico capturado de la cámara ni consultas DNS reales de la cámara.",
        "Un puerto abierto no demuestra que un protocolo esté soportado; el estado de cada protocolo se basa en respuestas observadas o se marca como no probado/inconcluso.",
        "Bluetooth LE se utiliza para descubrimiento y configuración; no transporta el vídeo de la cámara.",
        "Las direcciones MAC solo se registran cuando Android o la tabla ARP las exponen; su ausencia no implica que el dispositivo no tenga MAC.",
        "En UDP, la falta de respuesta se registra como desconocido, nunca como cerrado.",
        "Los certificados TLS autofirmados o no confiables hacen fallar la conexión HTTPS; no se desactiva la verificación de certificados.",
        "Los resultados corresponden únicamente a dispositivos y redes locales para los que el usuario confirmó autorización. No se usan credenciales de Yi IoT ni se modifica firmware."
    )

    fun statusKey(status: String): String = when (status.uppercase()) {
        "CONFIRMED" -> "confirmed"
        "PROBABLE" -> "probable"
        "NOT_DETECTED" -> "not_detected"
        "NOT_TESTED" -> "not_tested"
        "INCONCLUSIVE" -> "inconclusive"
        else -> "inconclusive"
    }

    fun statusLabel(status: String): String =
        FindingStatus.entries.firstOrNull { it.name == status.uppercase() }?.label ?: status

    fun build(
        session: SessionEntity,
        device: DeviceEntity?,
        bleObservation: BleObservationEntity?,
        ports: List<PortResultEntity>,
        findings: List<FindingEntity>,
        gatt: List<GattRecordEntity>,
        snapshots: List<CloudSnapshotEntity>,
        observations: List<ObservationEntity>,
        generatedAtMs: Long = System.currentTimeMillis(),
        appVersion: String = "1.0.0",
        qr: List<QrAnalysisEntity> = emptyList(),
        wifi: List<WifiSnapshotEntity> = emptyList(),
        services: List<NetworkServiceEntity> = emptyList(),
        videos: List<VideoAnalysisEntity> = emptyList(),
        connectivity: List<ConnectivityScenarioEntity> = emptyList(),
        comparisons: List<ComparisonEntity> = emptyList(),
        allDevices: List<DeviceEntity> = emptyList()
    ): DiagnosticReport {
        val reportDevice = device?.let { d ->
            val confidence = parseConfidence(d.confidence)
            ReportDevice(
                name = d.friendlyName,
                type = d.deviceType.lowercase(),
                ipAddress = d.localIp,
                macAddress = d.macAddress,
                manufacturer = d.manufacturer,
                model = d.model,
                firmware = d.firmware,
                chipset = d.chipset,
                bluetooth_identifier = d.bluetoothId,
                authentication_status = d.authStatus,
                confidence = confidence.name.lowercase(),
                confidence_label = confidence.label,
                confidence_score = d.confidenceScore,
                diagnostic_confidence = scoreToLevel(d.confidenceScore),
                evidence = d.evidence.lines().map { it.trim() }.filter { it.isNotEmpty() },
                notes = d.notes.takeIf { it.isNotBlank() },
                discovery_timestamp = Formatters.timestamp(d.discoveryTimestamp),
                last_seen = Formatters.timestamp(d.lastSeen),
                source = d.source.lowercase()
            )
        }
        val scopedFindings = if (device != null) findings.filter { it.deviceId == device.id } else findings
        val scopedPorts = if (device != null) ports.filter { it.deviceId == device.id } else ports
        val scopedGatt = if (device != null) gatt.filter { it.deviceId == device.id } else gatt
        val scopedSnapshots = if (device != null) snapshots.filter { it.deviceId == device.id } else snapshots
        val scopedObservations = observations.filter { if (device == null) true else it.deviceId == device.id }
            .sortedBy { it.timestamp }
        val scopedQr = if (device != null) qr.filter { it.deviceId == device.id } else qr
        val scopedWifi = if (device != null) wifi.filter { it.deviceId == device.id || it.deviceId == null } else wifi
        val scopedServices = if (device != null) services.filter { it.deviceId == device.id || it.deviceId == null } else services
        val scopedVideos = if (device != null) videos.filter { it.deviceId == device.id } else videos
        val latestVideo = scopedVideos.maxByOrNull { it.timestamp }
        val scopedConnectivity = if (device != null) connectivity.filter { it.deviceId == device.id } else connectivity
        val scopedComparisons = if (device != null) comparisons.filter { it.deviceAId == device.id || it.deviceBId == device.id } else comparisons

        val gattReports = scopedGatt.map {
            ReportGattCharacteristic(
                service_uuid = it.serviceUuid,
                characteristic_uuid = it.characteristicUuid,
                properties = it.properties,
                readable = it.readable,
                writable = it.writable,
                notifiable = it.notifiable,
                cccd_present = it.cccdPresent,
                value = it.value
            )
        }
        val bluetooth = ReportBluetooth(
            discovered = device?.bluetoothId != null || bleObservation != null || scopedGatt.isNotEmpty(),
            bluetooth_identifier = device?.bluetoothId ?: bleObservation?.address,
            bluetooth_name = device?.bluetoothName ?: bleObservation?.name,
            rssi = bleObservation?.rssi,
            rssi_label = bleObservation?.rssi?.let { Formatters.rssiLabel(it) },
            manufacturer_data = bleObservation?.manufacturerData,
            service_uuids = bleObservation?.serviceUuids,
            connectable = bleObservation?.connectable,
            services = gattReports,
            note = if (scopedGatt.isEmpty()) "No se enumeraron servicios GATT en esta sesión; no implica que no existan." else "Servicios y características GATT anunciados. Solo se leyeron características legibles; no se escribieron comandos."
        )
        val portReports = scopedPorts.sortedWith(compareBy({ it.port }, { it.transport })).map {
            val state = runCatching { PortState.valueOf(it.state) }.getOrDefault(PortState.UNKNOWN)
            ReportPort(
                port = it.port,
                transport = it.transport,
                state = state.name.lowercase(),
                state_label = state.label,
                response_time_ms = it.responseTimeMs,
                detail = it.detail,
                timestamp = Formatters.timestamp(it.timestamp)
            )
        }
        val network = ReportNetwork(
            discovered = device?.localIp != null,
            ip_address = device?.localIp,
            mac_address = device?.macAddress,
            subnet = session.subnet,
            wifi_ssid = session.wifiSsid,
            phone_ip = session.phoneIp,
            gateway = scopedSnapshots.maxByOrNull { it.capturedAt }?.gateway,
            ports = portReports,
            open_ports = scopedPorts.filter { it.transport == "TCP" && it.state == "OPEN" }.map { it.port }.distinct().sorted()
        )
        val findingReports = scopedFindings.sortedBy { it.protocol }.map {
            ReportFinding(
                protocol = it.protocol.lowercase(),
                status = statusKey(it.status),
                status_label = statusLabel(it.status),
                endpoint = it.endpoint,
                detail = it.detail,
                evidence = it.evidence,
                auth_required = it.authRequired,
                timestamp = Formatters.timestamp(it.timestamp),
                source = "CamProbe/${it.protocol}",
                method = methodFor(it.protocol)
            )
        }
        val protocolNames = listOf("RTSP", "ONVIF", "ONVIF_MEDIA", "HTTP", "HTTPS", "HLS", "HTTP_VIDEO", "RTP", "WEBRTC", "P2P", "MQTT", "WEBSOCKET", "PROPRIETARY")
        val protocolStatuses = protocolNames.associateWith { proto ->
            aggregateStatus(scopedFindings.filter { it.protocol == proto })
        }
        val protocols = ReportProtocols(
            rtsp = protocolStatuses["RTSP"] ?: "not_tested",
            onvif = protocolStatuses["ONVIF"] ?: "not_tested",
            http = protocolStatuses["HTTP"] ?: "not_tested",
            https = protocolStatuses["HTTPS"] ?: "not_tested",
            proprietary = protocolStatuses["PROPRIETARY"] ?: "not_tested",
            hls = protocolStatuses["HLS"] ?: "not_tested",
            onvif_media = protocolStatuses["ONVIF_MEDIA"] ?: "not_tested",
            http_video = protocolStatuses["HTTP_VIDEO"] ?: "not_tested",
            rtp = protocolStatuses["RTP"] ?: "not_tested",
            webrtc = protocolStatuses["WEBRTC"] ?: "not_tested",
            p2p = protocolStatuses["P2P"] ?: "not_tested",
            mqtt = protocolStatuses["MQTT"] ?: "not_tested",
            websocket = protocolStatuses["WEBSOCKET"] ?: "not_tested",
            ssdp = if (scopedServices.any { it.source == "SSDP" }) "confirmed" else "not_tested",
            mdns = if (scopedServices.any { it.source == "MDNS" }) "confirmed" else "not_tested",
            details = findingReports
        )

        val cloudStatus = evaluateCloudStatus(scopedSnapshots, protocolStatuses["RTSP"] ?: "not_tested")
        val snapshotReports = scopedSnapshots.sortedBy { it.capturedAt }.map { s ->
            val scenario = runCatching { CloudScenario.valueOf(s.scenario) }.getOrNull()
            val dns = runCatching { json.decodeFromString<List<DnsObservation>>(s.dnsResultsJson) }.getOrDefault(emptyList())
            val local = runCatching { json.decodeFromString<List<CloudPortCheck>>(s.localServicesJson) }.getOrDefault(emptyList())
            ReportCloudSnapshot(
                scenario = s.scenario,
                scenario_label = scenario?.label ?: s.scenario,
                captured_at = Formatters.timestamp(s.capturedAt),
                wifi_ssid = s.wifiSsid,
                phone_ip = s.phoneIp,
                gateway = s.gateway,
                internet_available = s.internetAvailable,
                dns_results = dns.map { ReportDns(it.domain, it.addresses, it.error, it.elapsedMs) },
                local_services = local.map {
                    val state = runCatching { PortState.valueOf(it.state) }.getOrDefault(PortState.UNKNOWN)
                    ReportLocalService(it.port, state.name.lowercase(), state.label, it.responseTimeMs)
                },
                rtsp_responded = s.rtspResponded,
                note = s.note.takeIf { it.isNotBlank() }
            )
        }
        val cloud = ReportCloud(
            status = cloudStatus.name.lowercase(),
            status_label = cloudStatus.label,
            explanation = cloudStatus.explanation,
            snapshots = snapshotReports
        )

        val observationReports = scopedObservations.map {
            val confidence = parseConfidence(it.confidence)
            ReportObservation(
                timestamp = Formatters.timestamp(it.timestamp),
                category = it.category,
                message = it.message,
                confidence = confidence.name.lowercase(),
                confidence_label = confidence.label
            )
        }
        val baseAssessment = buildAssessment(
            rtsp = protocolStatuses["RTSP"] ?: "not_tested",
            onvif = protocolStatuses["ONVIF"] ?: "not_tested",
            http = protocolStatuses["HTTP"] ?: "not_tested",
            proprietary = protocolStatuses["PROPRIETARY"] ?: "not_tested",
            cloud = cloudStatus,
            bleDiscovered = bluetooth.discovered,
            gattCount = scopedGatt.size,
            findings = scopedFindings
        )
        val assessment = if (latestVideo?.verdict == "LOCAL_VIDEO_CONFIRMED") {
            baseAssessment.copy(
                local_video_direct_possible = "Sí: el análisis de vídeo confirmó una fuente local. " + latestVideo.detail.take(260),
                independent_android_integration_feasible = "Sí para la fuente de vídeo local confirmada; la integración completa de configuración, control y nube sigue sujeta a pruebas adicionales."
            )
        } else baseAssessment
        val overallConfidence = when {
            protocolStatuses["RTSP"] == "confirmed" || protocolStatuses["ONVIF"] == "confirmed" || latestVideo?.verdict == "LOCAL_VIDEO_CONFIRMED" -> "high"
            device?.confidence == ConfidenceLevel.CONFIRMED.name -> "high"
            device?.confidence == ConfidenceLevel.PROBABLE.name || scopedFindings.any { it.status == "CONFIRMED" || it.status == "PROBABLE" } -> "medium"
            else -> "low"
        }
        val limitations = commonLimitations + buildList {
            if (session.wifiSsid == null) add("No se pudo leer el SSID de la Wi-Fi (permiso de ubicación no concedido, ubicación desactivada o restricción del fabricante). La IP y la subred sí se obtuvieron de la conexión activa.")
            if (device?.localIp != null && scopedPorts.isEmpty()) add("No se realizó un análisis de puertos completo de este dispositivo; los estados de protocolos no probados no equivalen a no soportados.")
            if (device?.macAddress == null) add("No se obtuvo la MAC del dispositivo: Android suele ocultar la tabla ARP a aplicaciones sin privilegios.")
        }
        val qrReports = scopedQr.sortedBy { it.timestamp }.map { q ->
            val fields = runCatching { json.decodeFromString<List<QrField>>(q.fieldsJson) }.getOrDefault(emptyList())
            val ids = runCatching { json.decodeFromString<List<String>>(q.identifiersJson) }.getOrDefault(emptyList())
            ReportQr(
                timestamp = Formatters.timestamp(q.timestamp), format = q.format, label = q.label,
                raw_redacted = q.rawRedacted,
                fields = fields.map { ReportQrField(it.key, it.value, it.category, it.sensitive) },
                identifiers = ids, model = q.model, manufacturer = q.manufacturer,
                confidence = q.confidence, sha256 = q.sha256
            )
        }
        val wifiReports = scopedWifi.sortedByDescending { it.capturedAt }.map { w ->
            val nets = runCatching { json.decodeFromString<List<WifiNetworkInfo>>(w.networksJson) }.getOrDefault(emptyList())
            val aps = runCatching { json.decodeFromString<List<WifiNetworkInfo>>(w.possibleCameraApsJson) }.getOrDefault(emptyList()).map { it.ssid }
            ReportWifi(
                captured_at = Formatters.timestamp(w.capturedAt), ssid = w.ssid, bssid = w.bssid, ip_address = w.ipAddress,
                gateway = w.gateway, subnet = w.subnet, frequency_mhz = w.frequencyMhz, band = WifiAnalyzer.bandForFrequency(w.frequencyMhz), rssi = w.rssi,
                link_speed_mbps = w.linkSpeedMbps, internet_available = w.internetAvailable, wifi_connected = w.wifiConnected,
                networks = nets.map { ReportWifiNetwork(it.ssid, it.bssid, it.rssi, it.band, it.security, it.possibleCameraAp, it.note) },
                possible_camera_aps = aps, note = w.note.takeIf { it.isNotBlank() }
            )
        }
        val serviceReports = scopedServices.sortedByDescending { it.timestamp }.map {
            ReportNetworkService(
                timestamp = Formatters.timestamp(it.timestamp), source = it.source, protocol = it.protocol, name = it.name,
                host = it.host, port = it.port, details = it.details, confidence = it.confidence
            )
        }
        val videoReport = latestVideo?.let { v ->
            ReportVideo(
                timestamp = Formatters.timestamp(v.timestamp), rtsp_status = v.rtspStatus, rtsp_url = v.rtspUrl,
                sdp_video_codecs = v.sdpVideoCodecs, sdp_audio_codecs = v.sdpAudioCodecs, resolution = v.resolution,
                onvif_media_status = v.onvifMediaStatus, onvif_stream_uri = v.onvifStreamUri,
                hls_status = v.hlsStatus, hls_url = v.hlsUrl, hls_resolution = v.hlsResolution, hls_codecs = v.hlsCodecs,
                http_video_status = v.httpVideoStatus, webrtc_status = v.webrtcStatus, p2p_status = v.p2pStatus,
                verdict = v.verdict, detail = v.detail
            )
        }
        val connectivityReports = scopedConnectivity.sortedBy { it.capturedAt }.map { c ->
            val scenario = runCatching { ConnectivityScenario.valueOf(c.scenario) }.getOrNull()
            ReportConnectivity(
                scenario = c.scenario, label = scenario?.label ?: c.scenario, captured_at = Formatters.timestamp(c.capturedAt),
                camera_detected = c.cameraDetected, camera_ip = c.cameraIp, phone_wifi = c.phoneWifi,
                internet_available = c.internetAvailable, services_summary = c.servicesSummary, rtsp_responded = c.rtspResponded,
                video_availability = c.videoAvailability, internet_dependency = c.internetDependency,
                errors = c.errors.takeIf { it.isNotBlank() }, note = c.note.takeIf { it.isNotBlank() }
            )
        }
        val deviceNames = allDevices.associate { it.id to it.friendlyName } + (device?.let { mapOf(it.id to it.friendlyName) } ?: emptyMap())
        val comparisonReports = scopedComparisons.sortedByDescending { it.timestamp }.map { c ->
            val signals = runCatching { json.decodeFromString<List<ComparisonSignal>>(c.signalsJson) }.getOrDefault(emptyList())
            val label = when (c.verdict) {
                "SAME_PROFILE" -> "Mismo perfil"
                "SAME_FAMILY_PROBABLE" -> "Misma familia: probable"
                "DIFFERENT_PROFILE" -> "Perfil diferente o sin coincidencias"
                else -> "Evidencia insuficiente"
            }
            ReportComparison(
                timestamp = Formatters.timestamp(c.timestamp), device_a_id = c.deviceAId, device_b_id = c.deviceBId,
                device_a_name = deviceNames[c.deviceAId], device_b_name = deviceNames[c.deviceBId],
                score = c.score, verdict = c.verdict, verdict_label = label, summary = c.details,
                signals = signals.map { ReportComparisonSignal(it.name, it.matched, it.strong, it.weight, it.detail) }
            )
        }
        return DiagnosticReport(
            application_version = appVersion,
            generated_at = Formatters.timestamp(generatedAtMs),
            generated_at_epoch_ms = generatedAtMs,
            session = ReportSession(
                id = session.id,
                name = session.name,
                started_at = Formatters.timestamp(session.startedAt),
                finished_at = session.finishedAt?.let { Formatters.timestamp(it) },
                status = session.status,
                wifi_ssid = session.wifiSsid,
                phone_ip = session.phoneIp,
                subnet = session.subnet
            ),
            device = reportDevice,
            bluetooth = bluetooth,
            network = network,
            protocols = protocols,
            cloud_dependency = cloud,
            observations = observationReports,
            gatt_services = gattReports,
            qr_analyses = qrReports,
            wifi_snapshots = wifiReports,
            network_services = serviceReports,
            video_analysis = videoReport,
            connectivity_tests = connectivityReports,
            comparisons = comparisonReports,
            assessment = assessment,
            limitations = limitations,
            confidence = overallConfidence
        )
    }

    fun evaluateCloudStatus(snapshots: List<CloudSnapshotEntity>, rtspStatus: String): CloudDependencyStatus {
        if (snapshots.isEmpty()) return CloudDependencyStatus.UNKNOWN
        val localOnly = snapshots.any { it.scenario == CloudScenario.NO_INTERNET_LOCAL_ONLY.name && it.rtspResponded }
        return if (rtspStatus == "confirmed" && localOnly) {
            CloudDependencyStatus.PROBABLE_LOCAL_PATH
        } else {
            CloudDependencyStatus.INCONCLUSIVE_REQUIRES_CAPTURE
        }
    }

    private fun aggregateStatus(findings: List<FindingEntity>): String {
        if (findings.isEmpty()) return "not_tested"
        val rank = mapOf(
            "CONFIRMED" to 5,
            "PROBABLE" to 4,
            "INCONCLUSIVE" to 3,
            "NOT_DETECTED" to 2,
            "NOT_TESTED" to 1
        )
        val best = findings.maxByOrNull { rank[it.status.uppercase()] ?: 0 } ?: return "not_tested"
        return statusKey(best.status)
    }

    private fun buildAssessment(
        rtsp: String,
        onvif: String,
        http: String,
        proprietary: String,
        cloud: CloudDependencyStatus,
        bleDiscovered: Boolean,
        gattCount: Int,
        findings: List<FindingEntity>
    ): ReportAssessment {
        val rtspFinding = findings.firstOrNull { it.protocol == "RTSP" && statusKey(it.status) == rtsp }
        val onvifFinding = findings.firstOrNull { it.protocol == "ONVIF" && statusKey(it.status) == onvif }
        val propFinding = findings.firstOrNull { it.protocol == "PROPRIETARY" }
        val rtspText = when (rtsp) {
            "confirmed" -> "Sí, confirmado" + (rtspFinding?.endpoint?.let { " en $it" } ?: "")
            "probable" -> "Probable, sin confirmación completa"
            "inconclusive" -> "Inconcluso: hay indicios sin confirmación"
            "not_detected" -> "No detectado en los puertos y pruebas realizadas"
            else -> "No probado"
        }
        val onvifText = when (onvif) {
            "confirmed" -> "Sí, confirmado" + (onvifFinding?.endpoint?.let { " en $it" } ?: "")
            "probable" -> "Probable, sin confirmación completa"
            "inconclusive" -> "Inconcluso: hay indicios sin confirmación"
            "not_detected" -> "No detectado en los puertos y pruebas realizadas"
            else -> "No probado"
        }
        val localPossible = when (rtsp) {
            "confirmed" -> "Sí: RTSP confirmado. El vídeo local sería técnicamente accesible con un cliente RTSP estándar, sujeto a autenticación y códecs."
            "probable", "inconclusive" -> "Probable/inconcluso: hay indicios de RTSP, pero no una confirmación completa."
            else -> "No determinado: no se confirmó RTSP."
        }
        val proprietaryText = when {
            proprietary == "confirmed" || proprietary == "probable" -> "Hay evidencia de un servicio propietario: ${propFinding?.detail ?: "ver hallazgos"}."
            proprietary == "inconclusive" -> "Posible servicio propietario/inconcluso (${propFinding?.endpoint ?: "puertos abiertos"}); no se identifica un protocolo P2P concreto."
            else -> "No determinado. La ausencia de RTSP/ONVIF no descarta un protocolo P2P propietario."
        }
        val canWorkWithoutInternet = when (cloud) {
            CloudDependencyStatus.PROBABLE_LOCAL_PATH -> "Ruta local probable según el escenario declarado 'sin internet'; no verificado de forma independiente."
            CloudDependencyStatus.INCONCLUSIVE_REQUIRES_CAPTURE -> "No determinado. Se necesita una prueba con la cámara aislada de internet y captura de tráfico."
            CloudDependencyStatus.UNKNOWN -> "No determinado. Aún no se completó el procedimiento de comparación de escenarios."
        }
        val integration = if (rtsp == "confirmed" || onvif == "confirmed") {
            "Sí para integración local mediante los protocolos estándar confirmados. La gestión remota/P2P y la autenticación en la nube no están confirmadas."
        } else {
            "No determinado: se requieren más pruebas de RTSP/ONVIF/P2P y del tráfico de la cámara."
        }
        val firmware = if (rtsp == "confirmed" || onvif == "confirmed") {
            "Evitable si la integración usa los protocolos estándar confirmados. CamProbe no modificó el firmware."
        } else {
            "No determinado. CamProbe no modificó el firmware ni intentó escribir en la cámara."
        }
        val additional = buildList {
            add("Captura de tráfico de la cámara con Wireshark o espejo de puerto del router para observar DNS, TCP y endpoints externos (Android no puede hacerlo).")
            add("Completar los 5 escenarios de comparación (sin configurar, configurada, inactiva, vídeo activo y sin internet) y revisar logs DNS/DHCP del router.")
            if (rtsp != "confirmed") add("Probar RTSP con rutas/credenciales autorizadas o capturar las solicitudes de la app oficial; no se han adivinado contraseñas.")
            if (onvif != "confirmed") add("Verificar WS-Discovery con multicast permitido (sin aislamiento de clientes) y confirmar el servicio de dispositivo ONVIF.")
            if (onvif == "confirmed") add("Probar GetDeviceInformation/GetCapabilities con credenciales ONVIF autorizadas si el equipo lo requiere.")
            if (bleDiscovered && gattCount == 0) add("Conectar y enumerar GATT del dispositivo BLE en modo configuración para documentar servicios y características.")
            add("Confirmar autenticación RTSP/ONVIF, códecs y reproducción local sin internet.")
        }
        val summary = buildString {
            append("RTSP: ").append(rtspText).append(". ONVIF: ").append(onvifText).append(". ")
            append("Dependencia de nube: ").append(cloud.label).append(". ")
            append(if (rtsp == "confirmed" || onvif == "confirmed") "La integración local por protocolos estándar es viable en principio; " else "La viabilidad de integración local sigue sin confirmarse; ")
            append("no se modificó firmware y la captura de tráfico externo queda pendiente.")
        }
        return ReportAssessment(
            local_video_direct_possible = localPossible,
            rtsp_available = rtspText,
            onvif_available = onvifText,
            proprietary_p2p_possible = proprietaryText,
            cloud_auth_required = "No determinado con este diagnóstico. CamProbe no captura tráfico de la cámara ni credenciales de Yi IoT; se requiere captura DNS/TCP externa.",
            can_work_without_internet = canWorkWithoutInternet,
            independent_android_integration_feasible = integration,
            firmware_modification_needed = firmware,
            additional_analysis_required = additional,
            summary = summary
        )
    }

    private fun methodFor(protocol: String): String = when (protocol) {
        "RTSP" -> "OPTIONS/DESCRIBE RTSP"
        "ONVIF" -> "WS-Discovery + SOAP GetSystemDateAndTime/GetDeviceInformation/GetCapabilities"
        "ONVIF_MEDIA" -> "SOAP GetCapabilities/GetProfiles/GetStreamUri"
        "HTTP", "HTTPS" -> "GET HTTP/HTTPS y cabeceras"
        "HLS" -> "GET lista #EXTM3U"
        "HTTP_VIDEO" -> "Inspección de Content-Type/HTML"
        "MQTT" -> "CONNECT/CONNACK MQTT sin credenciales"
        "WEBSOCKET" -> "Handshake HTTP Upgrade WebSocket"
        "PROPRIETARY", "P2P" -> "Puertos convencionales abiertos; sin captura"
        else -> "Sonda de red"
    }

    private fun parseConfidence(value: String): ConfidenceLevel =
        ConfidenceLevel.entries.firstOrNull { it.name == value.uppercase() } ?: ConfidenceLevel.INCONCLUSIVE

    private fun scoreToLevel(score: Int): String = when {
        score >= 70 -> "high"
        score >= 35 -> "medium"
        else -> "low"
    }
}
