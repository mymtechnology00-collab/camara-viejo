# Guía de pruebas de CamProbe

## 1. Pruebas automatizadas y verificación realizada

CamProbe 2.0.3 es la edición mínima basada exactamente en 1.0.2: mismo código, DEX byte a byte (2.768.944 bytes, 3.371 clases, 17.878 métodos), sin módulos nuevos. Se creó porque 2.0.0–2.0.2 no completaban la instalación en el móvil Android 7 del usuario.

Ejecutar:

```bash
./gradlew testDebugUnitTest
```

Resultado de la compilación de referencia (Sandbox, JDK 17, Android SDK 35, Gradle 8.9): **23 pruebas, 6 suites, 0 fallos**.

| Suite | Qué comprueba |
|---|---|
| `Ipv4UtilsTest` | Parseo IPv4, máscara, red/broadcast, límite /24, subred /25, misma subred, rangos privados/unicast. |
| `PortListParserTest` | Lista por defecto con los puertos solicitados, separadores, deduplicación, rangos inválidos y máximo de 64 puertos. |
| `RtspProbeTest` | OPTIONS 200 con métodos públicos, DESCRIBE con SDP de vídeo, reto 401 Basic y rechazo de respuestas no RTSP. |
| `HttpProbeTest` | Código HTTP, Server, título, WWW-Authenticate, rechazo de respuestas RTSP o basura. |
| `OnvifProbeTest` | ProbeMatch WS-Discovery con XAddrs/Types/Scopes, descarte de tráfico no ONVIF, campos de GetDeviceInformation, cabeceras Basic y Digest. |
| `ReportBuilderTest` | Informe completo con dispositivo, BLE/GATT, puertos, protocolos, nube, evaluación, estado sin datos, JSON y escape HTML. |

Verificación del APK:

```bash
$ANDROID_HOME/build-tools/35.0.0/apksigner verify --verbose --min-sdk-version 23 --print-certs dist/CamProbe-2.0.3.apk
$ANDROID_HOME/build-tools/35.0.0/aapt2 dump badging dist/CamProbe-2.0.3.apk
$ANDROID_HOME/build-tools/35.0.0/zipalign -c -v 4 dist/CamProbe-2.0.3.apk
sha256sum dist/CamProbe-2.0.3.apk
```

Comprobado: firma v1 (JAR) y v2 presentes y válidas al verificar con `--min-sdk-version 23` (v3 omitido deliberadamente en esta edición); manifiesto con `minSdkVersion=24` (Android 7.0), `targetSdkVersion=35` y `extractNativeLibs=true`; APK de 1.499.049 bytes (1,5 MB); `zipalign` correcto; SHA-256 `52433adea7fd79b2ec10a60acb6cd6c40212858ceb5971b2ceeb5aff5f575396`. En el DEX release se conservan `CamProbeDatabase_Impl`, los serializadores de todos los modelos de informe y `DnsObservation`/`CloudPortCheck`.

Nota: `apksigner verify` sin `--min-sdk-version` usa el `minSdk` del manifiesto (24) y por eso puede mostrar `v1: false` aunque los archivos JAR de firma estén presentes; con `--min-sdk-version 23` se comprueba que v1 y v2 son válidas (v3 se omite en la edición Android 7). Android 7.0+ usa v2, y v1 queda como respaldo para instaladores y herramientas antiguas.

**Prueba en emulador Android 7.0 (API 24, x86_64, AOSP, sin Google Play):** el APK 2.0.3 se instaló con `adb install -r` (33 s en emulación por software, sin KVM) y la app arrancó correctamente (unos 9 s); se abrió la pantalla de inicio y la de Ajustes sin errores. El APK 1.0.1 también se instaló y arrancó en el mismo emulador (39 s en frío). La instalación en el emulador ejecuta `dex2oat --compiler-filter=interpret-only` durante unos 15 s y luego completa el registro del paquete; no se observó ningún fallo del paquete. En un teléfono Android 7 físico el tiempo depende de CPU, almacenamiento y Play Protect.

**No se pudo probar en un dispositivo físico ni en una cámara E27 real dentro del Sandbox.** Las pruebas siguientes deben ejecutarse en hardware antes de considerar la app validada para campo.

## 2. Preparación del dispositivo de prueba

1. Instalar el APK: `adb install -r dist/CamProbe-2.0.3.apk`.
2. Conceder permisos desde **Ajustes → Permisos y privacidad**. Probar primero con todos los permisos concedidos; después repetir con permisos denegados para verificar que la app explica el bloqueo y no falla.
3. Activar **Ajustes → Autorización de uso**. Sin esa confirmación, los botones de escaneo deben mostrar un aviso y no ejecutar nada.
4. Anotar: modelo del teléfono, versión de Android, router, SSID (2,4 GHz), IP del teléfono, IP de la cámara y nombre BLE observado.

## 3. Checklist en dispositivo físico

### 3.1 Inicio y sesiones

- [ ] Primer arranque: se crea «Sesión 1», la UI carga y no hay cierres.
- [ ] «Nueva sesión» cierra la anterior y crea la siguiente; el historial muestra ambas.
- [ ] Al tocar una sesión del historial se abre Informes con esa sesión seleccionada.
- [ ] Girar la pantalla no pierde la sesión ni la selección.

### 3.2 Bluetooth LE

- [ ] Con Bluetooth apagado, pulsar «Escanear Bluetooth LE»: la app pide activarlo o muestra un mensaje claro; no se cuelga.
- [ ] Con la cámara E27 en modo configuración, el escaneo de 15 s muestra `CAM_4SFH05250526` (o el nombre real), dirección, RSSI, manufacturer data y UUIDs si el anuncio los incluye.
- [ ] La lista se actualiza con el RSSI y no se duplican filas por el mismo dispositivo.
- [ ] «Detener escaneo» termina el escaneo de inmediato.
- [ ] «Ver perfil» abre el perfil BLE con el nombre y la evidencia.
- [ ] «Enumerar GATT» conecta, enumera servicios/características y muestra propiedades READ/WRITE/NOTIFY/INDICATE, CCCD y valores de las características READ. No debe escribir características ni solicitar emparejamiento no autorizado.
- [ ] Configurar la cámara en Yi IoT, crear una nueva sesión y repetir el escaneo: si el dispositivo BLE ya no aparece, se registra una observación de «ya no aparece» con confianza Inconcluso. Si el escaneo falla por Bluetooth apagado, no debe generar ausencias falsas.
- [ ] Probar con dispositivos BLE ajenos a la cámara: no se etiquetan como cámara; solo como dispositivos BLE.

### 3.3 Red local

- [ ] Conectado a la Wi-Fi de la cámara, «Escanear red local» muestra IP del teléfono, subred y hosts. El contador avanza y no se cuelga.
- [ ] Si el router es /24 se exploran 254 hosts como máximo. En una red /16 la app limita la exploración a la /24 del teléfono y lo indica en el informe.
- [ ] El propio teléfono no aparece como dispositivo.
- [ ] Un host con puerto 80 o 554 abierto aparece con esos puertos en la evidencia; uno sin puertos abiertos puede aparecer solo si está en ARP.
- [ ] La MAC aparece cuando Android la expone; si no, se muestra «no disponible» sin inventarla.
- [ ] Con datos móviles o red fuera de Wi-Fi/Ethernet, la app rechaza el escaneo con un mensaje comprensible.
- [ ] Activar el punto de acceso del teléfono y escanear no debe explorar fuera de la subred local.

### 3.4 Análisis de puertos

- [ ] Analizar un dispositivo con IP local muestra todos los puertos configurados con estado, tiempo y detalle.
- [ ] Un puerto cerrado conocido (por ejemplo 23 en una cámara típica) debe figurar Cerrado o Timeout, no Abierto.
- [ ] Cambiar la lista en Ajustes (por ejemplo `80, 554, 9999`) y guardar: el siguiente análisis usa exactamente esa lista. Los valores inválidos muestran error y no se guardan.
- [ ] Restaurar la lista deja los 12 puertos por defecto.
- [ ] Las sondas UDP 1900, 3702 y 5353 aparecen como Abierto si hay respuesta o Desconocido si no la hay; nunca Cerrado.
- [ ] Un puerto 554 abierto que no responde RTSP no debe marcar RTSP como Confirmado.
- [ ] Cambiar la IP de un perfil descarta puertos y hallazgos anteriores y obliga a analizar de nuevo.

### 3.5 RTSP

- [ ] Si la cámara expone RTSP, OPTIONS recibe una respuesta `RTSP/1.0`; el hallazgo queda Confirmado con endpoint `rtsp://IP:puerto/`.
- [ ] Si OPTIONS devuelve 200, se prueba DESCRIBE a la raíz y se registra si el SDP anuncia `m=video`.
- [ ] Un reto 401/403 se registra como autenticación requerida con el esquema observado. No se prueban contraseñas.
- [ ] Si no hay puertos RTSP abiertos, el estado es No detectado y el detalle aclara que no equivale a no soportado.

### 3.6 ONVIF

- [ ] En una red sin aislamiento de clientes, WS-Discovery debe recibir ProbeMatch si la cámara anuncia ONVIF. El perfil se crea como «Cámara IP sin confirmar» con confianza Probable y evidencia del anuncio.
- [ ] El análisis prueba `GetSystemDateAndTime`; si responde SOAP ONVIF, el protocolo queda Confirmado.
- [ ] Sin credenciales, un 401 se registra como autenticación requerida o Inconcluso, no como Confirmado si no hay SOAP/WS-Discovery.
- [ ] Con credenciales ONVIF correctas, GetDeviceInformation rellena fabricante/modelo/firmware y GetCapabilities indica Media/PTZ. Con credenciales incorrectas se registra «credenciales rechazadas».
- [ ] Verificar en el informe JSON que no aparece la contraseña ni el nombre de usuario ONVIF.
- [ ] Repetir con la cámara en una red con aislamiento de clientes: WS-Discovery puede fallar; el detalle debe decirlo y no confundirlo con «no soportado».

### 3.7 HTTP y HTTPS

- [ ] Una cámara con web en el puerto 80 muestra HTTP Confirmado, código, Server y título.
- [ ] HTTPS con certificado autofirmado se marca Inconcluso con detalle de handshake TLS fallido; no se desactiva la verificación.
- [ ] Un puerto abierto que devuelve binario o RTSP no se marca como HTTP.

### 3.8 Nube y cinco escenarios

Para cada escenario, capturar una instantánea en **Nube** y, en paralelo, una captura externa con Wireshark (ver [docs/INVESTIGATION_GUIDE.md](docs/INVESTIGATION_GUIDE.md)):

1. Cámara encendida, sin configurar.
2. Configurada mediante Yi IoT.
3. Inactiva.
4. Mostrando vídeo en Yi IoT.
5. Sin internet, solo conectada al router local (bloquear WAN de la cámara en el router, no cambiar firmware).

Comprobar:

- [ ] Cada instantánea guarda escenario, hora, SSID/IP, gateway, internet validado, DNS del teléfono y servicios locales del dispositivo.
- [ ] En el escenario 5, si RTSP está confirmado y responde, el estado pasa a «Ruta local probable (según escenario declarado)».
- [ ] Si RTSP no está confirmado o no respondió en el escenario 5, el estado es «Inconcluso: requiere captura externa».
- [ ] La app nunca muestra «dependencia de nube confirmada» ni afirma haber capturado tráfico de la cámara.
- [ ] Los dominios DNS introducidos se resuelven desde el teléfono y el informe lo aclara.
- [ ] Si se introducen más de 8 dominios, solo se procesan 8.

### 3.9 Informes y exportación

- [ ] Exportar JSON con el selector de archivos de Android y abrirlo después: es JSON válido, incluye `application`, `device`, `bluetooth`, `network`, `protocols`, `cloud_dependency`, `observations`, `assessment`, `confidence`, `limitations`.
- [ ] Exportar HTML y abrirlo en el navegador: se ve correctamente y permite Imprimir → Guardar como PDF.
- [ ] Compartir JSON y HTML abre el menú del sistema y el archivo se puede abrir desde otra app.
- [ ] Un nombre o nota con `<script>` se muestra escapado en HTML.
- [ ] Cambiar de sesión en Informes permite exportar una sesión histórica.
- [ ] Un dispositivo sin análisis produce estados `not_tested`, no valores inventados.
- [ ] El informe no contiene contraseñas, usuarios ONVIF, tokens ni credenciales de Yi IoT.

### 3.10 Ajustes y datos

- [ ] Revocar un permiso y volver a Ajustes actualiza el estado a «No concedido».
- [ ] «Abrir ajustes Android» lleva a la ficha de la app.
- [ ] «Borrar todos los datos» pide confirmación, vacía la base y crea una sesión nueva.
- [ ] Desactivar la autorización bloquea BLE, red, análisis, GATT y capturas de nube.

## 4. Criterios de aceptación

La versión 2.0.3 se considera validada para un dispositivo y una cámara concretos cuando:

1. No hay cierres durante 30 minutos de uso con escaneos BLE, red, análisis y exportación.
2. BLE y GATT se comportan según la checklist sin escrituras no autorizadas.
3. Red local descubre la cámara y no explora fuera de la subred.
4. Los estados de protocolo coinciden con evidencia real (RTSP/ONVIF/HTTP) y nunca se confirman solo por puerto abierto.
5. Los cinco escenarios se guardan y el estado de nube es coherente con la regla documentada.
6. JSON y HTML se exportan, comparten y abren correctamente; no contienen secretos.
7. La captura externa con Wireshark confirma o refuta la dependencia de nube; el informe final de ingeniería responde a las preguntas de la sección 9 del encargo.

## 5. Registro de resultados

Anotar por prueba: fecha, teléfono, Android, cámara, router, resultado, evidencia (captura o informe) y observaciones. No adjuntar credenciales ni capturas con datos personales. Los informes generados por CamProbe son la evidencia principal; las capturas Wireshark se guardan por separado y no se suben automáticamente.
