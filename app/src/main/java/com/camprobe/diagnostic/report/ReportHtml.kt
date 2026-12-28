package com.camprobe.diagnostic.report

object ReportHtml {
    fun render(report: DiagnosticReport): String = buildString {
        append("<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"utf-8\">")
        append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        append("<title>CamProbe · Informe de diagnóstico</title>")
        append("<style>")
        append(
            """
            :root{--bg:#f4f8f7;--card:#ffffff;--ink:#102a33;--muted:#587078;--line:#d8e5e2;--accent:#0f8f83;--accent2:#0b5c6b;--warn:#a45a00;--bad:#a12b2b;--ok:#0b7a45;}
            *{box-sizing:border-box} body{margin:0;background:var(--bg);color:var(--ink);font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif;line-height:1.5}
            header{background:linear-gradient(135deg,#0b1f2a,#0b5c6b);color:#eafffb;padding:34px 28px}
            header h1{margin:0 0 4px;font-size:28px;letter-spacing:-.02em} header p{margin:2px 0;color:#b9ded8}
            main{max-width:1040px;margin:0 auto;padding:24px 18px 48px}
            section{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:20px;margin:0 0 18px;box-shadow:0 1px 2px rgba(16,42,51,.04)}
            h2{margin:0 0 14px;font-size:19px;color:var(--accent2);border-bottom:1px solid var(--line);padding-bottom:8px}
            h3{margin:18px 0 8px;font-size:15px;color:var(--accent2)}
            p{margin:6px 0} .muted{color:var(--muted)} .small{font-size:12.5px}
            .grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:12px}
            .kv{background:#f7fbfa;border:1px solid var(--line);border-radius:10px;padding:10px 12px}
            .kv .k{font-size:11px;text-transform:uppercase;letter-spacing:.06em;color:var(--muted);font-weight:700}
            .kv .v{font-size:14px;margin-top:3px;overflow-wrap:anywhere}
            .badge{display:inline-block;padding:3px 9px;border-radius:999px;font-size:12px;font-weight:700;border:1px solid transparent;white-space:nowrap}
            .b-ok{background:#dcf7e8;color:#075c35;border-color:#a9e5c3}
            .b-prob{background:#e6f2ff;color:#164b8a;border-color:#b8d5f5}
            .b-warn{background:#fff2d9;color:#7a4300;border-color:#f0d39f}
            .b-bad{background:#fde2e2;color:#7d1d1d;border-color:#f1b9b9}
            .b-neutral{background:#eef3f4;color:#455e66;border-color:#d6e0e2}
            table{width:100%;border-collapse:collapse;font-size:13.5px;margin:8px 0}
            th,td{text-align:left;padding:8px 9px;border-bottom:1px solid var(--line);vertical-align:top;overflow-wrap:anywhere}
            th{font-size:11.5px;text-transform:uppercase;letter-spacing:.05em;color:var(--muted);background:#f7fbfa}
            tr:last-child td{border-bottom:none}
            code{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;font-size:12.5px;background:#eef5f4;padding:1px 5px;border-radius:5px}
            ul{margin:6px 0 6px 20px;padding:0} li{margin:5px 0}
            .summary{font-size:15.5px;background:#eefaf7;border-left:4px solid var(--accent);padding:12px 14px;border-radius:8px}
            .note{background:#fffaf0;border-left:4px solid #d79a2b;padding:11px 13px;border-radius:8px;color:#5e3d05}
            .mono{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;font-size:12.5px;overflow-wrap:anywhere}
            footer{text-align:center;color:var(--muted);font-size:12px;margin-top:20px}
            @media print{body{background:#fff}section{box-shadow:none;break-inside:avoid}header{background:#0b1f2a !important;-webkit-print-color-adjust:exact;print-color-adjust:exact}}
            """.trimIndent()
        )
        append("</style></head><body>")
        append("<header><h1>CamProbe · Informe de diagnóstico</h1>")
        append("<p>Versión ${h(report.application_version)} · Generado ${h(report.generated_at)}</p>")
        append("<p>Sesión: ${h(report.session.name)} · Confianza global: ${badge(report.confidence, confidenceLabel(report.confidence))}</p></header>")
        append("<main>")

        // Resumen ejecutivo
        append("<section><h2>Resumen para ingeniería</h2>")
        append("<div class=\"summary\">${h(report.assessment.summary)}</div>")
        append("<table><tbody>")
        row("¿Vídeo directo por red local?", report.assessment.local_video_direct_possible)
        row("RTSP", report.assessment.rtsp_available)
        row("ONVIF", report.assessment.onvif_available)
        row("¿Protocolo P2P propietario?", report.assessment.proprietary_p2p_possible)
        row("¿Autenticación en la nube requerida?", report.assessment.cloud_auth_required)
        row("¿Puede funcionar sin internet?", report.assessment.can_work_without_internet)
        row("¿Integración Android independiente viable?", report.assessment.independent_android_integration_feasible)
        row("¿Modificación de firmware necesaria?", report.assessment.firmware_modification_needed)
        append("</tbody></table>")
        append("<h3>Análisis adicional necesario</h3><ul>")
        report.assessment.additional_analysis_required.forEach { append("<li>${h(it)}</li>") }
        append("</ul></section>")

        // Dispositivo
        append("<section><h2>Identificación del dispositivo</h2>")
        val d = report.device
        if (d == null) {
            append("<p class=\"muted\">No hay dispositivo seleccionado en este informe. El resto de secciones resume la sesión.</p>")
        } else {
            append("<div class=\"grid\">")
            kv("Nombre", d.name)
            kv("Tipo", d.type)
            kv("IP local", d.ipAddress)
            kv("MAC", d.macAddress)
            kv("Fabricante", d.manufacturer)
            kv("Modelo", d.model)
            kv("Firmware", d.firmware)
            kv("Chipset", d.chipset)
            kv("Identificador BLE", d.bluetooth_identifier)
            kv("Autenticación observada", d.authentication_status)
            kv("Confianza", "${d.confidence_label} (${d.confidence_score}/100)")
            kv("Origen del perfil", d.source)
            kv("Primera observación", d.discovery_timestamp)
            kv("Última observación", d.last_seen)
            append("</div>")
            if (d.evidence.isNotEmpty()) {
                append("<h3>Evidencia de identificación</h3><ul>")
                d.evidence.forEach { append("<li>${h(it)}</li>") }
                append("</ul>")
            }
            d.notes?.let { append("<h3>Notas</h3><p>${h(it)}</p>") }
        }
        append("</section>")

        // Bluetooth
        append("<section><h2>Bluetooth Low Energy</h2>")
        append("<p><strong>Detectado:</strong> ${if (report.bluetooth.discovered) "sí" else "no en esta sesión"}</p>")
        if (report.bluetooth.discovered) {
            append("<div class=\"grid\">")
            kv("Identificador", report.bluetooth.bluetooth_identifier)
            kv("Nombre anunciado", report.bluetooth.bluetooth_name)
            kv("Señal", report.bluetooth.rssi_label)
            kv("Connectable", report.bluetooth.connectable?.let { if (it) "sí" else "no" })
            kv("Service UUIDs", report.bluetooth.service_uuids)
            kv("Manufacturer data", report.bluetooth.manufacturer_data)
            append("</div>")
        }
        append("<p class=\"muted small\">${h(report.bluetooth.note)}</p>")
        if (report.bluetooth.services.isNotEmpty()) {
            append("<h3>Servicios y características GATT</h3><table><thead><tr><th>Servicio</th><th>Característica</th><th>Propiedades</th><th>Valor leído</th></tr></thead><tbody>")
            report.bluetooth.services.forEach { g ->
                append("<tr><td class=\"mono\">${h(g.service_uuid)}</td><td class=\"mono\">${h(g.characteristic_uuid)}</td><td>${h(g.properties)}</td><td class=\"mono\">${h(g.value ?: "—")}</td></tr>")
            }
            append("</tbody></table>")
        }
        append("</section>")

        // Red
        append("<section><h2>Red local y puertos</h2>")
        append("<div class=\"grid\">")
        kv("IP del dispositivo", report.network.ip_address)
        kv("MAC", report.network.mac_address)
        kv("Subred de la sesión", report.network.subnet)
        kv("Wi-Fi (SSID)", report.network.wifi_ssid)
        kv("IP del teléfono", report.network.phone_ip)
        append("</div>")
        if (report.network.ports.isEmpty()) {
            append("<p class=\"muted\">No hay resultados de puertos guardados para este dispositivo.</p>")
        } else {
            append("<table><thead><tr><th>Puerto</th><th>Transporte</th><th>Estado</th><th>Tiempo</th><th>Detalle</th></tr></thead><tbody>")
            report.network.ports.forEach { p ->
                append("<tr><td>${p.port}</td><td>${h(p.transport)}</td><td>${badge(portClass(p.state), p.state_label)}</td><td>${p.response_time_ms?.let { "$it ms" } ?: "—"}</td><td>${h(p.detail ?: "—")}</td></tr>")
            }
            append("</tbody></table>")
        }
        append("</section>")

        // Protocolos
        append("<section><h2>Protocolos detectados</h2>")
        append("<div class=\"grid\">")
        kvBadge("RTSP", report.protocols.rtsp)
        kvBadge("ONVIF", report.protocols.onvif)
        kvBadge("HTTP", report.protocols.http)
        kvBadge("HTTPS", report.protocols.https)
        kvBadge("Propietario", report.protocols.proprietary)
        append("</div>")
        if (report.protocols.details.isNotEmpty()) {
            append("<table><thead><tr><th>Protocolo</th><th>Estado</th><th>Endpoint</th><th>Detalle / evidencia</th></tr></thead><tbody>")
            report.protocols.details.forEach { f ->
                append("<tr><td>${h(f.protocol.uppercase())}</td><td>${badge(statusClass(f.status), f.status_label)}</td><td class=\"mono\">${h(f.endpoint ?: "—")}</td><td>${h(f.detail ?: "—")}${f.evidence?.let { "<br><span class=\"muted small\">${h(it)}</span>" } ?: ""}</td></tr>")
            }
            append("</tbody></table>")
        }
        append("</section>")

        // Nube
        append("<section><h2>Dependencia de servicios en la nube</h2>")
        append("<p><strong>Estado:</strong> ${badge(cloudClass(report.cloud_dependency.status), report.cloud_dependency.status_label)}</p>")
        append("<p>${h(report.cloud_dependency.explanation)}</p>")
        if (report.cloud_dependency.snapshots.isEmpty()) {
            append("<p class=\"muted\">No se grabaron instantáneas de los escenarios.</p>")
        } else {
            report.cloud_dependency.snapshots.forEach { s ->
                append("<h3>${h(s.scenario_label)} · ${h(s.captured_at)}</h3>")
                append("<div class=\"grid\">")
                kv("Internet validado (teléfono)", if (s.internet_available) "sí" else "no")
                kv("Wi-Fi / IP", listOfNotNull(s.wifi_ssid, s.phone_ip).joinToString(" · ").ifBlank { "—" })
                kv("Gateway", s.gateway)
                kv("RTSP local respondió", if (s.rtsp_responded) "sí" else "no")
                append("</div>")
                if (s.dns_results.isNotEmpty()) {
                    append("<p class=\"small\"><strong>DNS resuelto desde el teléfono (no son consultas de la cámara):</strong> ")
                    append(s.dns_results.joinToString("; ") { d ->
                        val result = if (d.addresses.isNotEmpty()) d.addresses.joinToString(", ") else (d.error ?: "sin respuesta")
                        "${h(d.domain)} → ${h(result)}"
                    })
                    append("</p>")
                }
                if (s.local_services.isNotEmpty()) {
                    append("<p class=\"small\"><strong>Servicios locales en esta instantánea:</strong> ")
                    append(h(s.local_services.joinToString(", ") { "${it.port}:${it.state_label}" }))
                    append("</p>")
                }
                if (!s.note.isNullOrBlank()) append("<p class=\"small\"><strong>Nota:</strong> ${h(s.note)}</p>")
            }
        }
        append("<div class=\"note\">${h(report.cloud_dependency.caveat)}</div>")
        append("</section>")

        // Observaciones
        append("<section><h2>Observaciones registradas</h2>")
        if (report.observations.isEmpty()) {
            append("<p class=\"muted\">Sin observaciones.</p>")
        } else {
            append("<table><thead><tr><th>Hora</th><th>Categoría</th><th>Observación</th><th>Confianza</th></tr></thead><tbody>")
            report.observations.forEach { o ->
                append("<tr><td>${h(o.timestamp)}</td><td>${h(o.category)}</td><td>${h(o.message)}</td><td>${badge(statusClass(o.confidence), o.confidence_label)}</td></tr>")
            }
            append("</tbody></table>")
        }
        append("</section>")

        // QR
        if (report.qr_analyses.isNotEmpty()) {
            append("<section><h2>Analisis QR (contenido redactado)</h2>")
            report.qr_analyses.forEach { q ->
                append("<h3>${h(q.format)} · ${h(q.timestamp)} · confianza ${h(q.confidence)}</h3>")
                append("<p class=\"mono\">${h(q.raw_redacted)}</p>")
                if (q.identifiers.isNotEmpty()) append("<p><strong>Identificadores:</strong> ${h(q.identifiers.joinToString(", "))}</p>")
                append("<p><strong>Modelo:</strong> ${h(q.model ?: "—")} · <strong>Fabricante:</strong> ${h(q.manufacturer ?: "—")} · <strong>Hash:</strong> <span class=\"mono\">${h(q.sha256.take(24))}…</span></p>")
                if (q.fields.isNotEmpty()) {
                    append("<table><thead><tr><th>Campo</th><th>Valor</th><th>Categoría</th></tr></thead><tbody>")
                    q.fields.forEach { f -> append("<tr><td>${h(f.key)}</td><td>${h(f.value)}</td><td>${h(f.category)}${if (f.sensitive) " (sensible)" else ""}</td></tr>") }
                    append("</tbody></table>")
                }
            }
            append("</section>")
        }
        // Wi-Fi
        if (report.wifi_snapshots.isNotEmpty()) {
            append("<section><h2>Wi-Fi y aprovisionamiento</h2>")
            report.wifi_snapshots.forEach { w ->
                append("<h3>${h(w.captured_at)} · ${h(w.ssid ?: "SSID no disponible")}</h3>")
                append("<div class=\"grid\">")
                kv("BSSID", w.bssid); kv("IP", w.ip_address); kv("Gateway", w.gateway); kv("Subred", w.subnet)
                kv("Banda / frecuencia", "${w.frequency_mhz?.let { "$it MHz" } ?: "—"}")
                kv("RSSI", w.rssi?.let { "$it dBm" }); kv("Internet validado", if (w.internet_available) "sí" else "no")
                append("</div>")
                if (w.possible_camera_aps.isNotEmpty()) append("<p><strong>Posibles AP de cámara (por nombre, no confirmado):</strong> ${h(w.possible_camera_aps.joinToString(", "))}</p>")
                if (w.networks.isNotEmpty()) {
                    append("<table><thead><tr><th>SSID</th><th>Banda</th><th>Seguridad</th><th>RSSI</th><th>Posible cámara</th></tr></thead><tbody>")
                    w.networks.forEach { n -> append("<tr><td>${h(n.ssid)}</td><td>${h(n.band)}</td><td>${h(n.security)}</td><td>${n.rssi} dBm</td><td>${if (n.possible_camera_ap) "sí (indicio)" else "no"}</td></tr>") }
                    append("</tbody></table>")
                }
            }
            append("</section>")
        }
        // Video
        report.video_analysis?.let { v ->
            append("<section><h2>Analisis de video</h2>")
            append("<p><strong>Veredicto:</strong> ${badge(if (v.verdict == "LOCAL_VIDEO_CONFIRMED") "b-ok" else "b-warn", v.verdict)} · ${h(v.timestamp)}</p>")
            append("<div class=\"grid\">")
            kvBadgeValue("RTSP", v.rtsp_status); kv("URL RTSP", v.rtsp_url); kv("Códecs vídeo (SDP)", v.sdp_video_codecs); kv("Códecs audio (SDP)", v.sdp_audio_codecs)
            kv("Resolución SDP", v.resolution); kvBadgeValue("ONVIF Media", v.onvif_media_status); kv("URI ONVIF", v.onvif_stream_uri)
            kvBadgeValue("HLS", v.hls_status); kv("URL HLS", v.hls_url); kv("HLS resolución/códecs", listOfNotNull(v.hls_resolution, v.hls_codecs).joinToString(" · ").ifBlank { null })
            kvBadgeValue("HTTP vídeo", v.http_video_status); kvBadgeValue("WebRTC", v.webrtc_status); kvBadgeValue("P2P", v.p2p_status)
            append("</div><p>${h(v.detail)}</p></section>")
        }
        // Servicios
        if (report.network_services.isNotEmpty()) {
            append("<section><h2>Servicios de red descubiertos</h2><table><thead><tr><th>Hora</th><th>Fuente</th><th>Protocolo</th><th>Nombre</th><th>Host:puerto</th><th>Detalle</th></tr></thead><tbody>")
            report.network_services.forEach { s -> append("<tr><td>${h(s.timestamp)}</td><td>${h(s.source)}</td><td>${h(s.protocol)}</td><td>${h(s.name ?: "—")}</td><td class=\"mono\">${h(s.host ?: "—")}:${s.port ?: "—"}</td><td>${h(s.details ?: "—")}</td></tr>") }
            append("</tbody></table></section>")
        }
        // Conectividad
        if (report.connectivity_tests.isNotEmpty()) {
            append("<section><h2>Pruebas de conectividad local (A-D)</h2><table><thead><tr><th>Escenario</th><th>Hora</th><th>Cámara</th><th>Wi-Fi tel.</th><th>Internet</th><th>RTSP</th><th>Vídeo</th><th>Dependencia</th><th>Errores/notas</th></tr></thead><tbody>")
            report.connectivity_tests.forEach { c -> append("<tr><td>${h(c.label)}</td><td>${h(c.captured_at)}</td><td>${if (c.camera_detected) "sí" else "no"} (${h(c.camera_ip ?: "—")})</td><td>${if (c.phone_wifi) "sí" else "no"}</td><td>${if (c.internet_available) "sí" else "no"}</td><td>${if (c.rtsp_responded) "sí" else "no"}</td><td>${h(c.video_availability)}</td><td>${h(c.internet_dependency)}</td><td>${h(listOfNotNull(c.errors, c.note).joinToString(" · ").ifBlank { "—" })}</td></tr>") }
            append("</tbody></table></section>")
        }
        // Comparaciones
        if (report.comparisons.isNotEmpty()) {
            append("<section><h2>Comparación de dispositivos</h2>")
            report.comparisons.forEach { c ->
                append("<h3>${h(c.device_a_name ?: c.device_a_id.toString())} vs ${h(c.device_b_name ?: c.device_b_id.toString())} · ${h(c.verdict_label)} (${c.score}/100)</h3>")
                append("<p>${h(c.summary)}</p><table><thead><tr><th>Señal</th><th>¿Coincide?</th><th>Peso</th><th>Detalle</th></tr></thead><tbody>")
                c.signals.forEach { s -> append("<tr><td>${h(s.name)}</td><td>${if (s.matched) "sí" else "no"}</td><td>${s.weight}</td><td>${h(s.detail)}</td></tr>") }
                append("</tbody></table>")
            }
            append("</section>")
        }

        // Limitaciones
        append("<section><h2>Limitaciones y alcance</h2><ul>")
        report.limitations.forEach { append("<li>${h(it)}</li>") }
        append("</ul></section>")

        append("<footer>Informe generado localmente por CamProbe. No se subió automáticamente a ningún servicio.</footer>")
        append("</main></body></html>")
    }

    private fun StringBuilder.row(label: String, value: String) {
        append("<tr><th style=\"width:34%\">${h(label)}</th><td>${h(value)}</td></tr>")
    }

    private fun StringBuilder.kv(key: String, value: String?) {
        append("<div class=\"kv\"><div class=\"k\">${h(key)}</div><div class=\"v\">${h(value ?: "—")}</div></div>")
    }

    private fun StringBuilder.kvBadge(key: String, status: String) {
        append("<div class=\"kv\"><div class=\"k\">${h(key)}</div><div class=\"v\">${badge(statusClass(status), protocolStatusLabel(status))}</div></div>")
    }

    private fun StringBuilder.kvBadgeValue(key: String, status: String) {
        append("<div class=\"kv\"><div class=\"k\">${h(key)}</div><div class=\"v\">${badge(videoStatusClass(status), videoStatusLabel(status))}</div></div>")
    }

    private fun videoStatusClass(status: String): String = when (status.uppercase()) {
        "CONFIRMED" -> "b-ok"
        "PROBABLE", "INCONCLUSIVE", "AUTH_REQUIRED", "INDETERMINATE" -> "b-warn"
        "NOT_DETECTED", "NOT_TESTED" -> "b-neutral"
        else -> "b-neutral"
    }

    private fun videoStatusLabel(status: String): String = when (status.uppercase()) {
        "CONFIRMED" -> "Confirmado"
        "PROBABLE" -> "Probable"
        "INCONCLUSIVE" -> "Inconcluso"
        "INDETERMINATE" -> "Indeterminado"
        "AUTH_REQUIRED" -> "Requiere autenticación"
        "NOT_DETECTED" -> "No detectado"
        "NOT_TESTED" -> "No probado"
        else -> status
    }

    private fun h(value: Any?): String = (value?.toString() ?: "").replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

    private fun badge(cssClass: String, label: String): String = "<span class=\"badge $cssClass\">${h(label)}</span>"

    private fun statusClass(status: String): String = when (status.lowercase()) {
        "confirmed", "high" -> "b-ok"
        "probable", "medium" -> "b-prob"
        "inconclusive", "low", "not_tested" -> "b-warn"
        "not_detected" -> "b-neutral"
        else -> "b-neutral"
    }

    private fun portClass(state: String): String = when (state.lowercase()) {
        "open" -> "b-ok"
        "closed" -> "b-neutral"
        "filtered", "timeout" -> "b-warn"
        else -> "b-neutral"
    }

    private fun cloudClass(status: String): String = when (status.lowercase()) {
        "probable_local_path" -> "b-prob"
        "inconclusive_requires_capture" -> "b-warn"
        else -> "b-neutral"
    }

    private fun protocolStatusLabel(status: String): String = when (status.lowercase()) {
        "confirmed" -> "Confirmado"
        "probable" -> "Probable"
        "not_detected" -> "No detectado"
        "not_tested" -> "No probado"
        "inconclusive" -> "Inconcluso"
        else -> status
    }

    private fun confidenceLabel(value: String): String = when (value.lowercase()) {
        "high" -> "Alta"
        "medium" -> "Media"
        "low" -> "Baja"
        else -> value
    }
}
