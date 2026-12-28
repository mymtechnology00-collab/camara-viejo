# CamProbe 2.0.2 — Advanced IoT Camera Discovery & Diagnostic System (Android 7+)

**CamProbe** es una aplicación Android de **diagnóstico y recopilación de evidencia** para investigar cámaras IP desconocidas, incluidas cámaras E27 con Wi-Fi 2,4 GHz que se configuran con Yi IoT. No controla la cámara, no transmite vídeo, no usa credenciales de Yi IoT y no modifica firmware.

Repositorio de esta edición: <https://github.com/mymtechnology00-collab/camara-viejo>

La versión original para Android 10+ (CamProbe 1.0.0) permanece sin cambios en <https://github.com/mymtechnology00-collab/Camara>.

## Novedades de CamProbe 2.0

- **QR Analyzer:** en esta edición ligera Android 7 se analiza el contenido QR pegado como texto (JSON/URL/WiFi/key-value), con identificadores, modelo/fabricante y redacción de contraseñas/tokens/claves. La lectura con cámara/importación de imagen (ZXing) queda en la edición completa 2.0.1.
- **BLE GATT Explorer:** servicios, características, propiedades, descriptores, lecturas, suscripción a notificaciones (CCCD estándar), línea temporal y modo aprovisionamiento de 12 s; escrituras deshabilitadas.
- **Wi-Fi Provisioning Analyzer:** red actual, banda/frecuencia, redes visibles, posibles SoftAP por nombre (indicio, no confirmado) e instantáneas de cambios.
- **Network Discovery ampliado:** SSDP/UPnP, mDNS/DNS-SD, ONVIF, MQTT (CONNECT/CONNACK), WebSocket y WebRTC hints.
- **Video Protocol Analyzer:** RTSP/SDP (códecs y resolución), ONVIF Media (GetCapabilities/GetProfiles/GetStreamUri), HLS, HTTP vídeo, RTP deducido de SDP, WebRTC y P2P sin inventar resultados.
- **Local Connectivity Test A-D:** alcance local, servicios, RTSP y veredicto de vídeo prudente.
- **Device Comparison:** QR, GATT, fabricante/modelo, protocolos y puertos; el mismo nombre BLE solo no basta.
- **Informes JSON, TXT, HTML y PDF** con fuente, fecha, método y confianza.
- **Diagnóstico completo** desde Inicio: red/puertos/protocolos, vídeo, servicios avanzados y Wi-Fi; QR, GATT y escenarios A-D quedan como pasos manuales.
- **2.0.2 (edición ligera Android 7):** sin ZXing (QR por cámara/imagen) ni `CHANGE_WIFI_STATE`; mismo manifiesto conservador que 1.0.2, `extractNativeLibs=true`, v1+v2, DEX 3,08 MB; instalación limpia 18 s / actualización 22 s en emulador API 24.

Arquitectura, módulos, protocolos y pendientes: [docs/CAMPROBE_2.0.md](docs/CAMPROBE_2.0.md). Ejemplo ilustrativo: [docs/report-example.json](docs/report-example.json).

## Descarga del APK

- **APK instalable (Android 7.0 o superior, 1,6 MB):** [CamProbe-2.0.2.apk](https://github.com/mymtechnology00-collab/camara-viejo/raw/main/dist/CamProbe-2.0.2.apk)
- **Suma SHA-256:** `2b3107e1b059c9e52b25a81c9608b76b3830dd8aae6c2ca95f59296cf2328558` ([SHA256SUMS.txt](https://github.com/mymtechnology00-collab/camara-viejo/blob/main/dist/SHA256SUMS.txt))
- **Código fuente completo:** [repositorio camara-viejo](https://github.com/mymtechnology00-collab/camara-viejo)

El APK es una compilación **release optimizada con R8**, con `minSdk 24` (Android 7.0) y firmada con **v1 (JAR) y v2** usando la **clave de depuración de Android** para permitir la instalación directa (sideload). Es instalable y verificable con `apksigner`, pero no está firmado con una clave de publicación propia ni preparado para Google Play. Para distribuir de forma amplia, genera tu propia clave y vuelve a firmar (ver [Compilación y firma](#compilación-y-firma)).

**Estado de verificación:** el proyecto compila en el Sandbox con JDK 17, Android SDK 35 y Gradle 8.9; pasan 36 pruebas unitarias; el APK 2.0.2 se generó, se firmó con v1+v2, se verificó con `apksigner` y `aapt2`, y se instaló/actualizó desde 1.0.2 y arrancó correctamente en un emulador Android 7.0 (API 24, x86_64), incluida la migración Room 1→2. Inicio, Herramientas y Ajustes abren sin errores. **No se dispone de un teléfono físico en el Sandbox**, por lo que las pruebas en hardware real (Android 7, BLE, Wi-Fi, cámara E27) siguen pendientes y se documentan en [TESTING.md](TESTING.md).

## Qué hace

| Módulo | Implementación |
|---|---|
| A. Bluetooth LE | Escaneo BLE de 15 s, nombre, dirección, RSSI, manufacturer data, UUIDs, connectable, conexión GATT, enumeración de servicios/características y lectura de características READ. Sin escrituras ni emparejamiento forzado. Compara dispositivos BLE ausentes respecto a la sesión anterior. |
| B. Red local | Detecta Wi-Fi activa, IP del teléfono, subred, gateway y tabla ARP si Android la expone. Descubre hosts con sondas TCP acotadas a la subred local (máximo /24) y WS-Discovery ONVIF. |
| C. Puertos | Escáner TCP configurable (lista por defecto: 80, 443, 554, 8554, 8000, 8080, 8443, 8899, 34567, 37777, 5000, 5001) con estados Abierto, Cerrado, Filtrado, Timeout y Desconocido. Sondas UDP específicas para SSDP (1900), WS-Discovery (3702) y mDNS (5353); sin respuesta se informa Desconocido, nunca Cerrado. |
| D. Protocolos | RTSP (OPTIONS y DESCRIBE a la raíz solo si hay respuesta), ONVIF (WS-Discovery, GetSystemDateAndTime, GetDeviceInformation y GetCapabilities con credenciales opcionales), HTTP/HTTPS (código, Server, título, reto de autenticación) y puertos propietarios convencionales sin inventar protocolos. |
| E. Identificación | Perfil editable con nombre, IP, MAC, fabricante, modelo, firmware, chipset, identificador BLE, autenticación, timestamps, evidencia y puntuación de confianza. |
| F. Análisis de nube | Procedimiento guiado de 5 escenarios con instantáneas de red, DNS desde el teléfono y servicios locales del dispositivo. Explica qué necesita Wireshark o captura en el router. |
| G. Interfaz | Jetpack Compose + Material 3: Inicio, Dispositivos, Bluetooth LE, detalle de dispositivo, Nube, Informes y Ajustes. Estados Confirmado, Probable, No detectado, No probado e Inconcluso. |
| H. Informes | JSON completo y HTML legible para imprimir o guardar como PDF. Exportación con Storage Access Framework y uso compartido con FileProvider. Nunca se suben automáticamente. |

## Inicio rápido

1. Instala `dist/CamProbe-2.0.2.apk` en un Android 7.0+ (activa «Instalar apps desconocidas» para el navegador o gestor de archivos).
2. Abre **Ajustes**, activa la confirmación de uso autorizado y concedes los permisos. La app explica cada permiso.
3. Conecta el teléfono a la misma red Wi-Fi local que la cámara.
4. En **Inicio**, pulsa **Escanear red local** y espera al descubrimiento.
5. Elige un dispositivo con IP y pulsa **Analizar dispositivo seleccionado**. Opcionalmente introduce credenciales ONVIF autorizadas; se usan solo en memoria.
6. Para BLE, pon la cámara en modo configuración, pulsa **Escanear Bluetooth LE** y revisa nombre, RSSI y datos anunciados. Con **Enumerar GATT** se leen los servicios y características anunciados.
7. En **Nube**, captura una instantánea por cada escenario y sigue la guía de [docs/INVESTIGATION_GUIDE.md](docs/INVESTIGATION_GUIDE.md).
8. En **Informes**, elige sesión y dispositivo, exporta JSON/HTML o comparte el informe.

## Permisos y privacidad

| Permiso | Uso |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Conexiones TCP/UDP y comprobaciones dentro de la red local. La app no sube informes ni telemetría. |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | Leer la red Wi-Fi activa y recibir respuestas multicast de WS-Discovery. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (Android 7-11) | Escaneo BLE en versiones antiguas. |
| `BLUETOOTH_SCAN` (Android 12+, `neverForLocation`) y `BLUETOOTH_CONNECT` | Descubrir y conectar a dispositivos BLE para enumerar GATT. |
| `ACCESS_FINE_LOCATION` y `ACCESS_COARSE_LOCATION` | Android 7-11 lo exige para BLE; en Android 12+ se usa para leer el SSID de la Wi-Fi. La app no obtiene ni envía tu ubicación. |
| `NEARBY_WIFI_DEVICES` (Android 13+, `neverForLocation`) | Consultar la red Wi-Fi activa. |

Privacidad y seguridad:

- No se solicitan credenciales de Yi IoT. Las credenciales ONVIF opcionales se mantienen solo en memoria, no se guardan en Room, no se registran en observaciones y no aparecen en los informes.
- No hay telemetría, analítica ni carga automática de informes. La base de datos Room es privada de la app y `allowBackup=false`.
- No se desactiva la verificación TLS. Un certificado autofirmado hace fallar HTTPS y se registra como Inconcluso.
- Solo se analizan IPs dentro de la subred local activa; las pruebas se bloquean si el usuario no confirmó la autorización de uso.
- No se escriben características GATT, no se intenta emparejar sin permiso, no se prueban contraseñas, no se modifica firmware y no se reinicia la cámara.

## Arquitectura

Arquitectura MVVM con separación por capas y dependencias manuales en `AppContainer`.

```
app/src/main/java/com/camprobe/diagnostic/
├── CamProbeApp.kt, MainActivity.kt
├── data/
│   ├── local/          Room: entidades, DAOs, base de datos (sesiones, dispositivos, BLE, puertos, hallazgos, GATT, nube, observaciones)
│   ├── prefs/          SettingsStore (autorización, sesión activa, puertos, timeout, selección)
│   └── repository/     CamProbeRepository: orquesta escaneos, análisis, nube, informes y persistencia
├── domain/model/       Enums de estado, confianza, escenarios, escenarios de nube y modelos de escaneo
├── scanner/
│   ├── BleScanner.kt          Escaneo BLE y cliente GATT (solo lectura)
│   ├── LocalNetworkProvider.kt Wi-Fi, IP, subred, gateway, ARP
│   ├── NetworkScanner.kt      Descubrimiento TCP/ARP/ONVIF acotado a /24
│   ├── PortScanner.kt         TCP connect y sondas UDP específicas
│   ├── RtspProbe.kt           OPTIONS/DESCRIBE y parser
│   ├── HttpProbe.kt           HTTP/HTTPS con TLS validado y parser
│   ├── OnvifProbe.kt          WS-Discovery, SOAP, Digest/Basic, parsers
│   └── CloudProbe.kt          DNS acotado, servicios locales, conectividad
├── report/             ReportModels, ReportBuilder, ReportHtml, ReportExporter
├── ui/
│   ├── CamProbeViewModel.kt   Estado y acciones
│   ├── components/            Componentes reutilizables, diálogos, permisos BLE
│   ├── navigation/            NavHost, barra superior e inferior
│   ├── screens/               Dashboard, Devices, Ble, DeviceDetail, Cloud, Reports, Settings
│   └── theme/                 Material 3, claro/oscuro
└── util/               Ipv4Utils, PortListParser, Formatters, PermissionUtils
```

Los escáneres y parsers están separados de Android cuando es posible, para poder probarlos con JUnit. Los detalles de cada etapa y archivo están en [docs/STAGE_REPORT.md](docs/STAGE_REPORT.md).

## Compilación y firma

Requisitos:

- JDK 17
- Android SDK Platform 35, Build-Tools 35.0.0 y Platform-Tools
- Gradle se descarga automáticamente mediante el wrapper 8.9 incluido

```bash
# 1. Configurar SDK (local.properties no se versiona)
echo "sdk.dir=/ruta/a/Android/Sdk" > local.properties

# 2. Pruebas unitarias
./gradlew testDebugUnitTest

# 3. APK de depuración
./gradlew assembleDebug
# Salida: app/build/outputs/apk/debug/app-debug.apk

# 4. APK release optimizado (R8 + recursos reducidos)
./gradlew assembleRelease
# Salida: app/build/outputs/apk/release/app-release.apk

# 5. Firmar con v1 (JAR) + v2 para el APK publicado
./scripts/sign-compat.sh
# Salida: dist/CamProbe-2.0.2.apk
```

También se puede abrir la carpeta del proyecto en Android Studio (Ladybug o posterior), sincronizar Gradle y ejecutar en un dispositivo físico.

**Firma:** `./gradlew assembleRelease` usa una configuración `releaseCompat` con la clave de depuración estándar (`~/.android/debug.keystore`). Como `minSdk` es 24, Android Gradle Plugin genera firma v2 (y v3); para esta edición Android 7 el APK publicado se pasa por `scripts/sign-compat.sh`, que fuerza v1 (JAR) + v2 y omite v3 deliberadamente (en API 24-27 no aporta nada y v1+v2 cubren Android 7-15). El script usa por defecto `androiddebugkey`; si la clave aún no existe, ejecuta antes `./gradlew assembleDebug` o ábrelo una vez en Android Studio.

Para una distribución con clave propia:

1. Genera un keystore: `keytool -genkeypair -v -keystore camprobe-release.jks -alias camprobe -keyalg RSA -keysize 2048 -validity 10000`.
2. Exporta `CAMPROBE_KEYSTORE`, `CAMPROBE_KEY_ALIAS`, `CAMPROBE_KEYSTORE_PASS` y `CAMPROBE_KEY_PASS`, y ejecuta `./scripts/sign-compat.sh` sobre el APK de release. También puedes sustituir la configuración `releaseCompat` en `app/build.gradle.kts` por tu propia configuración.
3. Vuelve a ejecutar `./gradlew assembleRelease` y el script de firma.

El keystore de depuración usado aquí es el estándar de Android; cualquiera con esa clave podría firmar una actualización. No lo uses para publicar en tiendas.

## Instalación

```bash
adb install -r dist/CamProbe-2.0.2.apk
```

O copia el APK al teléfono y ábrelo desde el gestor de archivos. La app pide Android 7.0 (API 24) como mínimo y tiene como objetivo API 35. Los iconos incluyen versiones PNG heredadas para Android 7.x y adaptativas para Android 8+.

## Instalación en Android 7 y tiempos de espera

La versión 2.0.2 es una edición ligera para Android 7: conserva `extractNativeLibs=true`, firma v1 (JAR) + v2, `minSdk 24`, y vuelve al manifiesto de 1.0.2 (sin `CHANGE_WIFI_STATE` ni `vmSafeMode`). Elimina ZXing y la lectura QR por cámara/imagen (el contenido QR pegado se sigue analizando), y usa resultados Wi-Fi en caché. El DEX baja de 3,25 MB/3.597 clases a 3,08 MB/3.501 clases. En el emulador Android 7.0 (API 24) la instalación limpia de 2.0.2 tardó 18 s y la actualización desde 1.0.2 22 s; la app abrió en ~11 s sin cuelgues. La 2.0.0/2.0.1 no llegaron a completar la instalación en el teléfono real del usuario; 1.0.2 sí.

En un teléfono Android 7 real la instalación puede tardar decenas de segundos o más porque el sistema ejecuta `dex2oat` (verificación de unas 3.400 clases de Jetpack Compose) y Play Protect puede escanear el APK. Si la pantalla se queda en «Instalando…» durante varios minutos:

1. Mantén la pantalla encendida y el teléfono conectado a corriente; no cierres el instalador.
2. Comprueba que hay al menos 100 MB libres y que no hay un diálogo de Play Protect o de análisis de paquetes detrás.
3. Instala desde **Ajustes → Aplicaciones → Acceso especial → Instalar apps desconocidas** o desde un gestor de archivos, no desde un visor de descargas.
4. Si sigue atascado, reinicia el teléfono y prueba con `adb install -r dist/CamProbe-2.0.2.apk`; `adb` muestra el error real si el instalador lo produce.
5. No es necesario desactivar Play Protect de forma permanente; si el escaneo es la causa, aparecerá una advertencia que puedes revisar antes de continuar.

## Metodología de análisis de nube

La app **no puede capturar el tráfico de la cámara** porque Android no permite captura pasiva de otro dispositivo. Lo que sí registra por escenario es:

- Red Wi-Fi del teléfono, IP/subred y gateway.
- Conectividad a internet validada por Android (`NetworkCapabilities.NET_CAPABILITY_VALIDATED`).
- Resolución DNS de los dominios que el usuario escriba, hecha **desde el teléfono** (no son las consultas de la cámara).
- Servicios TCP del dispositivo local y si RTSP local responde en ese momento.

El estado de dependencia de nube solo pasa a **Ruta local probable** si RTSP está confirmado y en el escenario «sin internet» RTSP local respondió. En cualquier otro caso queda **Inconcluso: requiere captura externa**. Para demostrar dependencia real de la nube hay que capturar DNS/TCP de la cámara con Wireshark o en un espejo de puerto del router. No se hace interceptación TLS, extracción de credenciales ni descifrado. El procedimiento completo está en [docs/INVESTIGATION_GUIDE.md](docs/INVESTIGATION_GUIDE.md).

## Limitaciones conocidas

- Sin dispositivo físico en el Sandbox: BLE, Wi-Fi real y una cámara E27 no se pudieron probar en hardware. Las pruebas unitarias cubren parsers, red, puertos e informes.
- La tabla ARP y las MAC suelen estar restringidas para apps sin privilegios; si no aparecen, se muestra «no disponible».
- El escaneo de red se limita a /24 aunque la red real sea mayor, para evitar exploraciones masivas.
- WS-Discovery y mDNS pueden fallar con aislamiento de clientes en el router; se indica en la interfaz y en el informe.
- El escaneo BLE en primer plano dura 15 s; en algunos fabricantes se detiene al apagar la pantalla. La dirección BLE puede ser aleatoria.
- ONVIF varía entre fabricantes: algunos dispositivos no responden a WS-Discovery o requieren HTTP Digest, HTTPS con certificado propio o autenticación WS-Security. La app prueba HTTP Basic/Digest y no hace WS-Security.
- RTSP no reproduce vídeo ni valida códecs; solo comprueba OPTIONS/DESCRIBE y retos de autenticación. No prueba credenciales RTSP.
- Los puertos propietarios abiertos (37777, 34567, 8899) se registran como indicios inconclusos; no se identifica un protocolo P2P concreto.
- HTTPS con certificados autofirmados se marca Inconcluso porque no se desactiva la validación TLS.
- El estado de nube se basa en el escenario declarado por el usuario; no es una medición independiente del tráfico de la cámara.
- La app no controla la cámara, no graba vídeo, no reproduce audio y no se integra con Yi IoT. Es una herramienta de diagnóstico.

## Pruebas

- **Unitarias:** 36 pruebas en 9 suites: red IPv4, puertos, RTSP/SDP, HTTP, ONVIF/Media, QR, comparador, SSDP/mDNS/HLS/SDP e informes. Ejecutar con `./gradlew testDebugUnitTest`.
- **Verificación del APK:** `apksigner verify --verbose --min-sdk-version 23 dist/CamProbe-2.0.2.apk` (v1+v2), `aapt2 dump badging` (minSdk 24), comprobación de `zipalign` y revisión de clases Room/serializadores en el DEX.
- **Guía física paso a paso:** [TESTING.md](TESTING.md).

## Documentación

- [TESTING.md](TESTING.md): pruebas automatizadas, checklist en dispositivo físico y criterios de aceptación.
- [docs/INVESTIGATION_GUIDE.md](docs/INVESTIGATION_GUIDE.md): procedimiento para las cámaras E27 con Yi IoT, cinco escenarios y captura con Wireshark.
- [docs/STAGE_REPORT.md](docs/STAGE_REPORT.md): archivos y responsabilidades por etapa, compilación y limitaciones.

## Licencia

No se ha definido una licencia para este repositorio. Si el proyecto se va a compartir o distribuir, añade la licencia que corresponda.
