# CamProbe: informe de etapas, archivos y compilación

Proyecto: **CamProbe 2.0.3 (edición mínima Android 7+, basada exactamente en 1.0.2)** · Paquete: `com.camprobe.diagnostic` · `minSdk 24` · `targetSdk 35`.

Repositorio de esta edición: <https://github.com/mymtechnology00-collab/camara-viejo>. La versión 1.0.0 para Android 10+ permanece en <https://github.com/mymtechnology00-collab/Camara>.

Este documento resume qué se creó en cada etapa, qué responsabilidad tiene cada archivo, qué se compiló y qué queda pendiente de prueba física. No sustituye al [README](../README.md), a [TESTING.md](../TESTING.md) ni a la [guía de investigación](INVESTIGATION_GUIDE.md).

## Nota 2.0.3

La versión publicada 2.0.3 usa exactamente el código de 1.0.2 (mismo DEX: 2.768.944 bytes, 3.371 clases, 17.878 métodos) y solo cambia versionCode/versionName. Los módulos 2.0 desarrollados en 2.0.0–2.0.2 siguen en el historial de Git, pero no se incluyen en esta edición mínima porque el móvil Android 7 no completaba la instalación con el DEX mayor.

## Resumen de compilación

| Elemento | Resultado |
|---|---|
| JDK | OpenJDK 17.0.21 |
| Android SDK | Platform 35, Build-Tools 35.0.0, Platform-Tools 37.0.3 |
| Gradle | 8.9 (wrapper incluido) |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.0.21 |
| Compose BOM | 2024.12.01 |
| Pruebas unitarias | 23 pruebas, 6 suites, 0 fallos (`./gradlew testDebugUnitTest`) |
| APK debug | Generado; ~57 MB (incluye todas las clases de iconos) |
| APK release | Generado; 1,5 MB (1.499.049 bytes), R8 + reducción de recursos, minSdk 24, extractNativeLibs=true, firmado con v1+v2 con clave de depuración |
| Verificación | `apksigner verify --min-sdk-version 23`: v1+v2 correctas; `aapt2`: minSdk 24; `zipalign` correcto; serializadores y Room presentes en el DEX; instalación y arranque correctos en emulador Android 7.0 (API 24) |
| APK publicado | `dist/CamProbe-2.0.3.apk` (1.499.049 bytes), SHA-256 `52433adea7fd79b2ec10a60acb6cd6c40212858ceb5971b2ceeb5aff5f575396` |
| Prueba en dispositivo físico | **Pendiente**: el Sandbox no tiene teléfono ni cámara E27 |

El APK release está firmado con la clave de depuración estándar de Android para permitir sideload. No es una firma de producción. Ver [Compilación y firma](../README.md#compilación-y-firma).

## Edición Android 7+ (1.0.2)

Cambios respecto a 1.0.0 para resolver el error de análisis de paquete en Android 7:

- `minSdk` baja de 29 a 24 (Android 7.0), manteniendo `targetSdk 35` y todas las funciones en versiones modernas.
- Todas las APIs posteriores a API 24 están protegidas con `Build.VERSION.SDK_INT`: permisos BLE/Wi-Fi de Android 12/13, `ScanResult.isConnectable` (API 26), `BluetoothGatt` moderno (API 33) y permisos de ubicación.
- Se sustituye `java.util.Base64` (API 26) por una codificación Base64 propia para el reto HTTP Basic de ONVIF.
- Se añaden iconos PNG heredados en `mipmap-mdpi` a `mipmap-xxxhdpi` para Android 7.x, manteniendo los iconos adaptativos de Android 8+.
- El APK se firma con v1 (JAR) y v2 mediante `scripts/sign-compat.sh` (v3 omitido en esta edición); la configuración de release usa `minSdk 24` y la clave de depuración para sideload.
- 1.0.2: `useLegacyPackaging=true` (`extractNativeLibs=true`) y firma v1+v2 sin v3; validado en emulador Android 7.0 (instalación y arranque).
- Se mantiene la versión 1.0.0 en el repositorio Camara para Android 10+; esta edición vive en `camara-viejo`.

## Etapa 1. Proyecto Android y pantalla principal

Archivos principales:

- `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/wrapper/*`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `local.properties` (no versionado).
- `app/src/main/AndroidManifest.xml`, `res/values/*`, `res/xml/file_paths.xml`, `res/drawable/ic_launcher_foreground.xml`, `res/mipmap-anydpi-v26/*`.
- `CamProbeApp.kt`, `MainActivity.kt`, `di/AppContainer.kt`.
- `ui/theme/Theme.kt`, `ui/navigation/CamProbeNavHost.kt`, `ui/components/Components.kt`.
- `ui/CamProbeViewModel.kt`, `ui/screens/DashboardScreen.kt`.

Responsabilidades:

- Gradle fija Kotlin 2.0.21, Compose, Room con KSP, Serialization y navegación.
- El manifiesto declara permisos BLE, Wi-Fi y red con `neverForLocation` en los permisos modernos; `FileProvider` para compartir informes; `usesCleartextTraffic` para interfaces locales HTTP.
- `AppContainer` construye Room, preferencias, repositorio y escáner BLE sin frameworks de inyección.
- `CamProbeRoot` define la navegación (Inicio, Dispositivos, BLE, Nube, Informes, Ajustes, detalle), barra superior e inferior y Snackbar.
- El dashboard muestra título, estado de sesión, contadores, y los tres botones solicitados: escanear Bluetooth, escanear red local y analizar dispositivo seleccionado; también lista dispositivos y sesiones recientes.

Resultado: compila. La primera compilación falló por errores de API en BLE/HTTP/ONVIF y tipos IPv4; se corrigieron y se verificó de nuevo.

Limitación: sin ejecución en dispositivo; la UI se validó por compilación, no por prueba visual automatizada.

## Etapa 2. Escaneo BLE y GATT

Archivos:

- `scanner/BleScanner.kt`
- `domain/model/Models.kt` (`BleDeviceInfo`, `GattCharacteristicData`)
- `data/local/Entities.kt` (`BleObservationEntity`, `GattRecordEntity`)
- `data/local/Daos.kt` (`BleDao`, `GattDao`)
- `data/repository/CamProbeRepository.kt` (`recordBleDevice`, `finishBleScan`, `saveGattRecords`)
- `ui/screens/BleScreen.kt`, `ui/screens/DeviceDetailScreen.kt`
- `util/PermissionUtils.kt`, `ui/components/Components.kt` (`rememberBleReadyLauncher`)

Responsabilidades:

- Escaneo BLE de 15 s con `BluetoothLeScanner`, filtro vacío, RSSI, manufacturer data, UUIDs y connectable. Se limita la frecuencia de actualización por dirección.
- Cada dispositivo crea un perfil BLE. Si el nombre empieza por `CAM`, se asigna confianza Probable (indicio, no confirmación) y se explica en la evidencia.
- La sesión actual se compara con la anterior: los dispositivos BLE ausentes generan una observación Inconcluso. Un error de escaneo no genera ausencias falsas.
- GATT: conexión `TRANSPORT_LE`, descubrimiento de servicios, lectura secuencial de características READ, registro de propiedades WRITE/NOTIFY/INDICATE y CCCD. No se escriben características ni se intenta emparejar.
- La pantalla BLE muestra resultados y permite enumerar GATT o abrir el perfil.

Resultado: compila; 3 pruebas relacionadas con BLE no son de hardware (no hay emulador con BLE). La lógica de escaneo/GATT no se ejecutó en un teléfono.

Limitación: la dirección BLE puede ser aleatoria; algunos fabricantes pausan el escaneo con la pantalla apagada; no se leen características que requieran autenticación o cifrado no disponible.

## Etapa 3. Descubrimiento de red local

Archivos:

- `util/Ipv4Utils.kt`
- `scanner/LocalNetworkProvider.kt`
- `scanner/NetworkScanner.kt`
- `data/repository/CamProbeRepository.kt` (`scanLocalNetwork`)
- `ui/screens/DevicesScreen.kt`

Responsabilidades:

- Obtener red activa, IP, prefijo, subred y gateway desde `ConnectivityManager`/`LinkProperties`; SSID desde `WifiManager` si hay permiso.
- Leer `/proc/net/arp` cuando Android lo permite.
- Explorar hosts de la subred con puertos de descubrimiento, en paralelo y con timeout corto. Limitar a /24 si la red es mayor.
- Ejecutar WS-Discovery ONVIF durante el descubrimiento y añadir los hosts que respondan.
- Crear o actualizar perfiles de red con IP, MAC, puertos abiertos, evidencia y confianza. Un host con 554 abierto no se declara cámara confirmada; si WS-Discovery responde, se marca «Cámara IP sin confirmar» con confianza Probable.

Resultado: compila; `Ipv4UtilsTest` cubre red /24, /25, /16 limitado, subred y rangos privados.

Limitación: Android restringe ARP y SSID; el aislamiento de clientes bloquea multicast; no se usa ICMP raw; el escaneo no explora redes externas.

## Etapa 4. Análisis de puertos

Archivos:

- `scanner/PortScanner.kt`
- `util/PortListParser.kt`
- `data/prefs/SettingsStore.kt`
- `ui/screens/SettingsScreen.kt`
- `ui/screens/DeviceDetailScreen.kt`

Responsabilidades:

- TCP connect con timeout configurable; clasificación Abierto, Cerrado, Filtrado, Timeout, Desconocido según excepción y mensaje.
- Sondas UDP específicas: SSDP/UPnP 1900, WS-Discovery 3702, mDNS 5353. Si no hay respuesta se guarda Desconocido, nunca Cerrado.
- Lista de puertos configurable (máximo 64, rango 1-65535) persistida en SharedPreferences; lista por defecto con los puertos del encargo más 8554.
- Resultados guardados por dispositivo y sesión.

Resultado: compila; `PortListParserTest` cubre lista, separadores, rangos y máximo.

Limitación: el estado Filtrado depende de los mensajes del sistema; no se usa SYN scan ni raw sockets; UDP sin respuesta no permite concluir cerrado.

## Etapa 5. RTSP, ONVIF, HTTP/HTTPS y protocolos propietarios

Archivos:

- `scanner/RtspProbe.kt`
- `scanner/HttpProbe.kt`
- `scanner/OnvifProbe.kt`
- `data/repository/CamProbeRepository.kt` (`analyzeDevice`)
- `ui/screens/DeviceDetailScreen.kt`

Responsabilidades:

- **RTSP:** OPTIONS en puertos abiertos 554/8554/10554/15554; DESCRIBE a la raíz solo si OPTIONS devuelve 200; se registran métodos públicos, reto de autenticación y presencia de `m=video`. No se prueban contraseñas ni rutas.
- **HTTP/HTTPS:** GET a la raíz en puertos abiertos; se guardan código, Server, título y reto de autenticación. HTTPS usa TLS con verificación por defecto y endpoint identification; certificado no confiable queda Inconcluso.
- **ONVIF:** WS-Discovery multicast con MulticastLock; fallback a `/onvif/device_service` en puertos HTTP abiertos; GetSystemDateAndTime sin autenticación; con credenciales opcionales, GetDeviceInformation y GetCapabilities; Basic y Digest; sin WSSE. Credenciales solo en memoria.
- **Propietario:** si 37777, 34567 o 8899 están abiertos se registra un hallazgo Inconcluso; no se atribuye protocolo P2P.
- **Identificación:** puntuación basada en evidencia (RTSP 35, ONVIF 35, HTTP 8, HTTPS 5, fabricante inferido 12, etc.); tipo IP_CAMERA solo con RTSP u ONVIF confirmado; confianza Confirmado/Probable/Inconcluso.

Resultado: compila; pruebas unitarias cubren parsers RTSP, HTTP, ONVIF, WS-Discovery y Basic/Digest. No se probó contra una cámara real.

Limitación: variantes ONVIF, HTTPS autofirmado, WS-Security, RTSP con rutas no estándar, aislamiento multicast y códecs no cubiertos. Las credenciales ONVIF no se persisten.

## Etapa 6. Perfiles de dispositivo e historial

Archivos:

- `data/local/Entities.kt`
- `data/local/Daos.kt`
- `data/local/CamProbeDatabase.kt`
- `data/repository/CamProbeRepository.kt`
- `ui/screens/DevicesScreen.kt`, `ui/screens/DeviceDetailScreen.kt`
- `ui/CamProbeViewModel.kt`

Responsabilidades:

- Room con ocho entidades: sesiones, dispositivos, observaciones BLE, resultados de puertos, hallazgos, GATT, instantáneas de nube y observaciones.
- Sesión activa persistida; «Nueva sesión» cierra la anterior y conserva el historial. Selección de dispositivo persistida.
- Edición manual de nombre, IP, MAC, Bluetooth, fabricante, modelo, firmware, chipset y notas. Si cambia la IP se descartan puertos y hallazgos obsoletos y se registra la observación.
- Detalle con identificación, evidencia, puertos, protocolos, GATT y acceso al informe.

Resultado: compila; pruebas de informe usan entidades reales. No hay prueba de migración porque la base es versión 1.

Limitación: sin exportación/importación de base de datos; «Borrar todos los datos» elimina todo y crea una sesión nueva.

## Etapa 7. Informes JSON y HTML

Archivos:

- `report/ReportModels.kt`
- `report/ReportBuilder.kt`
- `report/ReportHtml.kt`
- `report/ReportExporter.kt`
- `ui/screens/ReportsScreen.kt`
- `app/src/test/.../ReportBuilderTest.kt`

Responsabilidades:

- JSON con estructura solicitada y campos ampliados: sesión, dispositivo, BLE/GATT, red/puertos, protocolos, nube, observaciones, evaluación de ingeniería, limitaciones y confianza global.
- HTML con CSS embebido, secciones legibles, tabla de evaluación, estados, observaciones y estilos de impresión.
- Exportación con `CreateDocument` (SAF) y uso compartido con `FileProvider` desde caché; nada se sube automáticamente.
- La evaluación responde a las preguntas de la sección 9 sin sobreafirmar: RTSP/ONVIF confirmados, P2P no identificado, autenticación de nube no determinada sin captura, firmware evitable si hay protocolos estándar.

Resultado: compila; `ReportBuilderTest` verifica campos, estados, JSON, escape HTML, ausencia de datos inventados y regla de nube. El JSON se serializa con `kotlinx.serialization`; R8 conserva los serializadores comprobados en el DEX.

Limitación: PDF no se genera de forma nativa; el HTML se imprime o guarda como PDF desde el navegador. No se incluye captura de tráfico.

## Etapa 8. Pruebas y correcciones

Se ejecutaron:

- `./gradlew testDebugUnitTest`: 23 pruebas, 0 fallos.
- `./gradlew assembleDebug`: correcto (57 MB).
- `./gradlew assembleRelease` (1.0.2): correcto (1,5 MB) con R8, reducción de recursos, `minSdk 24`, `extractNativeLibs=true` y firma v1+v2 de depuración mediante `scripts/sign-compat.sh`.
- `apksigner verify --min-sdk-version 23`, `aapt2 dump badging`, `zipalign -c` e inspección de DEX.
- `adb install -r` y arranque en emulador Android 7.0 API 24 x86_64 (AOSP, sin Play Store): correctos; `dex2oat` interpret-only de ~15 s en emulación por software.

Correcciones durante la compilación:

- API de `ScanRecord`/`ScanResult` para manufacturer data y connectable.
- Expresión de opciones de regex en el parser HTTP.
- Nombre del campo `endpoint` en el resultado ONVIF.
- Conversión Long/Int en utilidades IPv4.
- Ajustes de memoria de Gradle: compilación Kotlin en proceso y un solo worker para evitar que el daemon muriera por falta de memoria en el Sandbox de 3,8 GB.
- Corrección importante de diseño: la captura de nube escanea los servicios locales de la **IP de la cámara**, no los del teléfono.
- Comparación BLE: un error de escaneo ya no genera ausencias falsas.
- Cambio de IP: invalida resultados anteriores.

Pendiente (no ejecutable en el Sandbox):

- Probar en al menos dos teléfonos Android 7-15 (empezando por el teléfono Android 7 del usuario) y con las cámaras E27 reales.
- Medir consumo, tiempos de escaneo y estabilidad de GATT en hardware.
- Ajustar ONVIF/RTSP según las respuestas reales de las cámaras.
- Completar el protocolo de captura Wireshark y adjuntar resultados al informe de ingeniería.
- Firmar con clave propia si se va a distribuir fuera del sideload.

Ver [TESTING.md](../TESTING.md) para el checklist completo.
