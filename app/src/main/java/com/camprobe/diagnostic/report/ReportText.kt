package com.camprobe.diagnostic.report

object ReportText {
    fun render(report: DiagnosticReport): String = buildString {
        add("CamProbe ${report.application_version} - Informe tecnico de diagnostico")
        add("Generado: ${report.generated_at}")
        add("Sesion: ${report.session.name} (${report.session.status})")
        add("Confianza global: ${report.confidence}")
        add("")
        add("=== RESUMEN PARA INGENIERIA ===")
        add(report.assessment.summary)
        add("Video directo local: ${report.assessment.local_video_direct_possible}")
        add("RTSP: ${report.assessment.rtsp_available}")
        add("ONVIF: ${report.assessment.onvif_available}")
        add("P2P/propietario: ${report.assessment.proprietary_p2p_possible}")
        add("Autenticacion nube: ${report.assessment.cloud_auth_required}")
        add("Funciona sin internet: ${report.assessment.can_work_without_internet}")
        add("Integracion Android independiente: ${report.assessment.independent_android_integration_feasible}")
        add("Firmware: ${report.assessment.firmware_modification_needed}")
        add("")
        report.device?.let { d ->
            add("=== DISPOSITIVO ===")
            add("Nombre: ${d.name}")
            add("Tipo: ${d.type} | Confianza: ${d.confidence_label} (${d.confidence_score}/100)")
            add("IP: ${d.ipAddress ?: "-"} | MAC: ${d.macAddress ?: "-"}")
            add("Fabricante: ${d.manufacturer ?: "-"} | Modelo: ${d.model ?: "-"} | Firmware: ${d.firmware ?: "-"} | Chipset: ${d.chipset ?: "-"}")
            add("BLE: ${d.bluetooth_identifier ?: "-"} (${report.bluetooth.bluetooth_name ?: "sin nombre"})")
            add("Autenticacion observada: ${d.authentication_status ?: "-"}")
            d.notes?.let { add("Notas: $it") }
            d.evidence.forEach { add("Evidencia: $it") }
            add("")
        }
        if (report.qr_analyses.isNotEmpty()) {
            add("=== QR (CONTENIDO REDACTADO) ===")
            report.qr_analyses.forEach { q ->
                add("- [${q.timestamp}] formato=${q.format}, confianza=${q.confidence}, hash=${q.sha256.take(16)}...")
                add("  Contenido: ${q.raw_redacted}")
                if (q.identifiers.isNotEmpty()) add("  Identificadores: ${q.identifiers.joinToString(", ")}")
                add("  Modelo: ${q.model ?: "-"} | Fabricante: ${q.manufacturer ?: "-"}")
                q.fields.forEach { f -> add("  ${f.key} = ${f.value} [${f.category}${if (f.sensitive) ", sensible" else ""}]") }
            }
            add("")
        }
        add("=== BLUETOOTH / GATT ===")
        add("Detectado: ${report.bluetooth.discovered} | ID: ${report.bluetooth.bluetooth_identifier ?: "-"} | RSSI: ${report.bluetooth.rssi_label ?: "-"}")
        add("UUIDs anunciados: ${report.bluetooth.service_uuids ?: "-"}")
        if (report.bluetooth.services.isNotEmpty()) {
            report.bluetooth.services.forEach { g -> add("- ${g.service_uuid} / ${g.characteristic_uuid} [${g.properties}] valor=${g.value ?: "-"} CCCD=${g.cccd_present}") }
        }
        add("")
        if (report.wifi_snapshots.isNotEmpty()) {
            add("=== WI-FI ===")
            report.wifi_snapshots.forEach { w ->
                add("- [${w.captured_at}] SSID=${w.ssid ?: "-"} BSSID=${w.bssid ?: "-"} IP=${w.ip_address ?: "-"} banda=${w.band ?: "-"} RSSI=${w.rssi ?: "-"} internet=${w.internet_available}")
                if (w.possible_camera_aps.isNotEmpty()) add("  Posibles AP de camara (por nombre, no confirmado): ${w.possible_camera_aps.joinToString(", ")}")
                add("  Redes visibles: ${w.networks.joinToString("; ") { "${it.ssid} (${it.band}, ${it.security}, ${it.rssi} dBm)" }.take(400)}")
            }
            add("")
        }
        add("=== RED Y PUERTOS ===")
        add("IP: ${report.network.ip_address ?: "-"} | MAC: ${report.network.mac_address ?: "-"} | Subred: ${report.network.subnet ?: "-"} | Wi-Fi: ${report.network.wifi_ssid ?: "-"} | Gateway: ${report.network.gateway ?: "-"}")
        report.network.ports.forEach { p -> add("- ${p.port}/${p.transport}: ${p.state_label} (${p.response_time_ms?.let { "$it ms" } ?: "-"}) ${p.detail ?: ""}") }
        add("")
        if (report.network_services.isNotEmpty()) {
            add("=== SERVICIOS DESCUBIERTOS (SSDP/UPnP, mDNS, MQTT, WebSocket) ===")
            report.network_services.forEach { s -> add("- [${s.timestamp}] ${s.source}/${s.protocol}: ${s.name ?: "-"} en ${s.host ?: "?"}:${s.port ?: "-"} (${s.confidence}) ${s.details ?: ""}") }
            add("")
        }
        add("=== PROTOCOLOS ===")
        add("RTSP=${report.protocols.rtsp} ONVIF=${report.protocols.onvif} ONVIF_MEDIA=${report.protocols.onvif_media} HTTP=${report.protocols.http} HTTPS=${report.protocols.https}")
        add("HLS=${report.protocols.hls} HTTP_VIDEO=${report.protocols.http_video} RTP=${report.protocols.rtp} WEBRTC=${report.protocols.webrtc} P2P=${report.protocols.p2p}")
        add("MQTT=${report.protocols.mqtt} WEBSOCKET=${report.protocols.websocket} SSDP=${report.protocols.ssdp} MDNS=${report.protocols.mdns}")
        report.protocols.details.forEach { f -> add("- ${f.protocol.uppercase()}: ${f.status_label} | ${f.endpoint ?: "-"} | ${f.detail ?: "-"} | metodo=${f.method ?: "-"} | fuente=${f.source} | ${f.timestamp}") }
        add("")
        report.video_analysis?.let { v ->
            add("=== ANALISIS DE VIDEO ===")
            add("Veredicto: ${v.verdict} | ${v.timestamp}")
            add("RTSP=${v.rtsp_status} ${v.rtsp_url ?: ""} | codecs video=${v.sdp_video_codecs.ifBlank { "-" }} | audio=${v.sdp_audio_codecs.ifBlank { "-" }} | resolucion=${v.resolution ?: "-"}")
            add("ONVIF Media=${v.onvif_media_status} URI=${v.onvif_stream_uri ?: "-"}")
            add("HLS=${v.hls_status} ${v.hls_url ?: ""} resolucion=${v.hls_resolution ?: "-"} codecs=${v.hls_codecs ?: "-"}")
            add("HTTP video=${v.http_video_status} | WebRTC=${v.webrtc_status} | P2P=${v.p2p_status}")
            add("Detalle: ${v.detail}")
            add("")
        }
        add("=== DEPENDENCIA DE NUBE ===")
        add("Estado: ${report.cloud_dependency.status_label}")
        add(report.cloud_dependency.explanation)
        report.cloud_dependency.snapshots.forEach { s -> add("- [${s.captured_at}] ${s.scenario_label}: internet=${s.internet_available}, RTSP respondio=${s.rtsp_responded}, servicios=${s.local_services.joinToString(", ") { "${it.port}:${it.state_label}" }}, DNS=${s.dns_results.joinToString("; ") { "${it.domain}=>${it.addresses.joinToString(",").ifBlank { it.error ?: "sin respuesta" }}" }}") }
        add("")
        if (report.connectivity_tests.isNotEmpty()) {
            add("=== PRUEBAS DE CONECTIVIDAD LOCAL (ESCENARIOS A-D) ===")
            report.connectivity_tests.forEach { c ->
                add("- [${c.captured_at}] ${c.label}: camara=${c.camera_detected}, IP=${c.camera_ip ?: "-"}, Wi-Fi telefono=${c.phone_wifi}, internet=${c.internet_available}, RTSP=${c.rtsp_responded}, video=${c.video_availability}, dependencia=${c.internet_dependency}")
                if (!c.services_summary.isBlank()) add("  Servicios: ${c.services_summary}")
                if (!c.errors.isNullOrBlank()) add("  Errores: ${c.errors}")
                if (!c.note.isNullOrBlank()) add("  Nota: ${c.note}")
            }
            add("")
        }
        if (report.comparisons.isNotEmpty()) {
            add("=== COMPARACION DE DISPOSITIVOS ===")
            report.comparisons.forEach { c ->
                add("- [${c.timestamp}] ${c.device_a_name ?: c.device_a_id} vs ${c.device_b_name ?: c.device_b_id}: ${c.verdict_label} (${c.score}/100)")
                add("  ${c.summary}")
                c.signals.forEach { s -> add("  - ${s.name}: ${if (s.matched) "coincide" else "no coincide"} (${s.weight} pts) ${s.detail}") }
            }
            add("")
        }
        add("=== OBSERVACIONES ===")
        report.observations.forEach { o -> add("- [${o.timestamp}] [${o.category}] ${o.message} (${o.confidence_label})") }
        add("")
        add("=== LIMITACIONES ===")
        report.limitations.forEach { add("- $it") }
        add("")
        add("=== ANALISIS ADICIONAL NECESARIO ===")
        report.assessment.additional_analysis_required.forEach { add("- $it") }
    }

    private fun StringBuilder.add(line: String) {
        append(line).append('\n')
    }
}
