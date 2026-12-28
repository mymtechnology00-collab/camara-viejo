# CamProbe 2.0 — Arquitectura, módulos, protocolos y pendientes

## Arquitectura

Se conserva la app existente (Kotlin, Compose Material 3, MVVM, Room, coroutines/Flow, `minSdk 24`, `targetSdk 35`) y se amplía por módulos. `CamProbeRepository` orquesta escaneos, persistencia y generación de informes; `CamProbeViewModel` expone estado y acciones; los escáneres y parsers están separados para pruebas JUnit.

Room pasa a versión 2 con migración no destructiva 1→2. Se añaden tablas: `qr_analyses`, `wifi_snapshots`, `network_services`, `gatt_events`, `connectivity_scenarios`, `video_analyses`, `comparisons`. Las tablas de 1.0.2 no se alteran.

## Módulos implementados

| Módulo | Implementación | Evidencia que produce |
|---|---|---|
| QR Analyzer | `scanner/QrAnalyzer.kt`, `QrImageDecoder.kt`, `ui/screens/QrScreen.kt` | Cámara del sistema o imagen; ZXing; JSON, URL, WiFi QR, key-value, texto; campos, identificadores, modelo/fabricante; secretos redactados; hash SHA-256; confianza ALTA/MEDIA/BAJA |
| BLE GATT Explorer | `scanner/BleScanner.kt`, `ui/screens/BleScreen.kt` | Escaneo, nombre, dirección, RSSI, manufacturer data, UUIDs, servicios/características, propiedades, descriptores, lecturas, suscripción CCCD a NOTIFY/INDICATE, notificaciones con timestamp, conexión/desconexión/errores; modo aprovisionamiento 12 s. Escrituras deshabilitadas |
| Wi-Fi Provisioning Analyzer | `scanner/WifiAnalyzer.kt`, `ui/screens/WifiScreen.kt` | SSID, BSSID, IP, gateway, subred, banda/frecuencia, RSSI, enlace, internet validado, redes visibles, posibles SoftAP por nombre (indicio), instantáneas y notas |
| Network Discovery | `NetworkScanner.kt`, `AdvancedNetworkProbes.kt`, `DevicesScreen.kt` | Hosts, IP/MAC, TCP, ONVIF, SSDP/UPnP, mDNS/DNS-SD, MQTT 1883/8883, WebSocket, nombres de servicios |
| Video Protocol Analyzer | `VideoScreen.kt`, `RtspProbe.kt` (SDP), `OnvifProbe.queryMediaStream`, `HttpProbe.kt`, `HlsProbe` | RTSP OPTIONS/DESCRIBE + códecs/resolución SDP; ONVIF Media GetCapabilities/GetProfiles/GetStreamUri; HLS; HTTP vídeo; RTP deducido de SDP; WebRTC hints; P2P; veredicto prudente |
| Local Connectivity Test | `scanner/CloudProbe.kt`, `ui/screens/ConnectivityScreen.kt` | Escenarios A-D: cámara detectada, IP, Wi-Fi del teléfono, internet, servicios, RTSP, disponibilidad de vídeo, dependencia, errores |
| Device Comparison | `scanner/DeviceComparator.kt`, `ui/screens/CompareScreen.kt` | Puntuación y señales: fabricante/modelo, QR/hash/identificadores, Jaccard GATT, protocolos, puertos, nombre BLE (peso débil y no concluyente) |
| Informes | `report/ReportBuilder.kt`, `ReportHtml.kt`, `ReportText.kt`, `ReportPdf.kt`, `ReportExporter.kt` | JSON, TXT, HTML y PDF; incluye QR redactado, BLE/GATT, Wi-Fi, red/servicios, protocolos, vídeo, nube, conectividad A-D, comparaciones, observaciones, método/fuente/fecha/confianza, evaluación y pendientes |
| Diagnóstico completo | `CamProbeViewModel.runFullDiagnostic` | Red/puertos/protocolos + vídeo + servicios avanzados + Wi-Fi; QR, GATT y escenarios A-D son pasos manuales |

## Protocolos y servicios comprobados

RTSP, ONVIF (descubrimiento, dispositivo y Media), HTTP, HTTPS, HLS, HTTP vídeo, RTP/RTCP (deducido de SDP, sin recibir flujo), WebSocket, MQTT, SSDP, UPnP, mDNS/DNS-SD, WebRTC (solo indicios, sin señalización completa), P2P/propietario (solo indicios por puertos, sin captura). Un protocolo solo se marca CONFIRMADO con una respuesta real; DETECTADO/NO DETECTADO/NO PROBADO/INDETERMINADO se distinguen en la interfaz y el informe.

## Seguridad y límites

- Se redactan contraseñas, tokens, claves, `WIFI:P` y parámetros sensibles de URL antes de guardar/mostrar/exportar QR; nunca se muestran en claro.
- No se escriben características BLE; solo lectura y suscripción estándar a notificaciones. No se intenta emparejar sin permiso, eludir autenticación ni descifrar TLS.
- No se recopilan contraseñas Wi-Fi ni se conecta a redes ajenas.
- La app no captura tráfico de la cámara. WebRTC/P2P/dependencia de nube requieren captura autorizada con Wireshark/router.
- `java.util.Base64` no se usa en Android (API 26); se mantiene compatibilidad API 24.

## Pruebas realizadas

- 36 pruebas unitarias, 9 suites, 0 fallos (`./gradlew testDebugUnitTest`): incluye QR/redacción, comparador, SSDP, mDNS (parser binario), SDP, HLS, ONVIF Media y pruebas previas.
- APK 2.0.1 release (R8) firmado v1+v2, `minSdk 24`, `extractNativeLibs=true`, `vmSafeMode=true`, `zipalign` correcto.
- Emulador Android 7.0 API 24 x86_64: instalación limpia 11 s y actualización desde 1.0.2 12 s; `vmSafeMode=true` redujo `dex2oat` a 8,4 s; arranque ~5 s sin cuelgues, migración Room 1→2 correcta; Inicio, Herramientas y Ajustes abren.
- **No probado en teléfono físico ni con cámara E27 real** en este Sandbox: BLE real, SoftAP, ONVIF Media con credenciales, HLS real, captura de notificaciones y comparación con dos cámaras requieren hardware.

## Pendientes / limitaciones

- Verificación en hardware real de BLE/GATT (notificaciones, descriptores), SoftAP y QR impreso.
- ONVIF Media solo se consulta si hay endpoint HTTP confirmado; variantes con WS-Security/HTTPS autofirmado pueden quedar inconclusas.
- WebRTC y P2P no se confirman sin captura/signalización; no se afirma compatibilidad de vídeo sin fuente confirmada.
- El escaneo Wi-Fi depende de permisos/ubicación y caché de Android; en Android 13+ el SSID puede ocultarse.
- QR: si el código está dañado o la foto no tiene nitidez, ZXing puede no decodificar; no se usa ML Kit.
- Esta versión no reproduce vídeo ni implementa MYCAM PRIVATE; solo diagnóstico.
