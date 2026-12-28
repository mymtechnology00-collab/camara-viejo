# Guía de investigación: cámaras E27 con Yi IoT

Esta guía explica cómo usar CamProbe para investigar una cámara E27 genérica que funciona con Yi IoT, sin asumir fabricante, chipset ni protocolos. El objetivo es reunir evidencia suficiente para decidir si una app Android independiente puede gestionar la cámara localmente y qué análisis adicional hace falta.

**Alcance:** solo dispositivos y redes propios o con autorización explícita. No se intercepta TLS, no se extraen credenciales, no se modifica firmware y no se ataca la cámara.

## 1. Material necesario

- Dos cámaras E27 de prueba (o una, repetir el procedimiento).
- Teléfono Android 7.0+ con CamProbe 1.0.1 instalada (edición `camara-viejo`).
- Red Wi-Fi 2,4 GHz de laboratorio con acceso al router.
- PC con Wireshark y, preferiblemente, un punto de acceso con espejo de puerto o captura Wi-Fi en modo monitor.
- Cuaderno o plantilla para registrar hora, escenario y observaciones.

Datos de partida del caso:

- Nombre BLE observado durante la autenticación: `CAM_4SFH05250526`.
- Wi-Fi 2,4 GHz.
- La cámara funciona con Yi IoT.
- Fabricante, chipset, firmware, RTSP, ONVIF y P2P: **desconocidos**.

No dar por hecho que el nombre BLE identifica al fabricante ni que el chipset sea Anyka, HiSilicon, Realtek u otro. El nombre `CAM_...` solo indica un anuncio BLE que puede corresponder a la interfaz de configuración.

## 2. Fase 0: inventario y línea base

1. Reinicia el router o anota su tabla de clientes DHCP: nombre, MAC, IP y hora de la cámara en cada estado.
2. Anota la versión de la app Yi IoT y la cuenta usada, sin compartir la contraseña.
3. Comprueba que el teléfono está en la misma subred que la cámara y que el router no tiene aislamiento de clientes activado (si lo tiene, actívalo solo para una prueba adicional y anótalo).
4. Crea en CamProbe la sesión «Línea base».

## 3. Fase 1: Bluetooth LE y GATT

1. Con la cámara alimentada, ponla en modo de emparejamiento o configuración según Yi IoT.
2. En CamProbe: **Inicio → Escanear Bluetooth LE**. Espera 15 s.
3. Registra:
   - Nombre anunciado (`CAM_4SFH05250526` u otro).
   - Dirección BLE (puede ser aleatoria y cambiar).
   - RSSI.
   - Manufacturer data (incluye el ID de empresa si aparece).
   - Service UUIDs y connectable.
4. Abre el perfil BLE y pulsa **Enumerar servicios GATT**. CamProbe lee las características con propiedad READ y registra propiedades WRITE/NOTIFY/INDICATE y CCCD. **No escribe valores.**
5. Interpretación:
   - Un servicio o característica BLE de configuración es evidencia de cómo la app oficial configura la red, no de que el vídeo viaje por BLE.
   - Un UUID estándar (por ejemplo 0x2A19 nivel de batería, 0x180F) no identifica a la cámara.
   - Si aparece un servicio propietario, anota su UUID y propiedades. No escribas comandos no documentados.
6. Termina la configuración en Yi IoT y repite el escaneo en una **sesión nueva**. CamProbe marcará los dispositivos BLE de la sesión anterior que ya no aparecen. Un cambio de presencia es un indicio de que la cámara salió del modo configuración; no lo consideres prueba concluyente.

## 4. Fase 2: red local, puertos y protocolos estándar

1. Con la cámara ya conectada a la Wi-Fi, en CamProbe: **Inicio → Escanear red local**.
2. Revisa que la app detecte la IP del teléfono, la subred y la puerta de enlace. El escaneo se limita a /24 aunque la red sea mayor.
3. Localiza la cámara por IP y MAC (o por correlación con la tabla DHCP si Android no expone la MAC). Selecciónala.
4. Pulsa **Analizar**. Se prueban los puertos configurados, RTSP, HTTP/HTTPS, ONVIF y puertos propietarios convencionales.
5. Registra en el perfil:
   - Puertos abiertos, cerrados, filtrados y timeout.
   - Resultado RTSP: confirmado o no detectado; si hay OPTIONS 200, métodos públicos y si DESCRIBE devuelve SDP con `m=video`; reto de autenticación.
   - Resultado ONVIF: WS-Discovery, endpoint, autenticación y GetCapabilities (Media/PTZ). Si conoces credenciales ONVIF autorizadas, introdúcelas; si no, déjalas vacías.
   - HTTP/HTTPS: código, Server, título y autenticación. Un certificado autofirmado aparecerá como Inconcluso.
   - Puertos 37777, 34567 o 8899: se registran como indicios inconclusos, no como protocolo identificado.
6. Regla de interpretación:
   - **Confirmado** exige una respuesta real del protocolo (por ejemplo `RTSP/1.0`, SOAP ONVIF o ProbeMatch WS-Discovery, HTTP válido).
   - Un puerto 554 abierto no confirma RTSP.
   - **No detectado** no significa **no soportado**; puede estar en otro puerto, requerir autenticación o estar bloqueado por el router.

## 5. Fase 3: comparación de cinco escenarios y captura externa

CamProbe no puede ver el tráfico de la cámara. Para la parte de nube se combinan dos fuentes:

- **Instantáneas de CamProbe:** red del teléfono, DNS resuelto desde el teléfono, servicios TCP/RTSP del dispositivo local y conectividad validada.
- **Captura externa:** Wireshark en un espejo de puerto del router o en un punto de acceso con captura. Nunca se descifra TLS.

### 5.1 Escenarios

| # | Escenario | Acción en la cámara | Acción en CamProbe | Captura externa |
|---|---|---|---|---|
| 1 | Encendida sin configurar | Cámara en modo configuración, sin cuenta | Escanear BLE y red; capturar instantánea «1» | 5 min con filtro `host <IP>` / DHCP |
| 2 | Configurada en Yi IoT | Completar configuración | Escanear red, analizar; capturar «2» | 5 min, idealmente sin ver vídeo |
| 3 | Inactiva | App Yi IoT cerrada, cámara en espera | Capturar «3» | 5 min en reposo |
| 4 | Vídeo activo | Abrir vídeo en Yi IoT | Capturar «4» mientras hay vídeo | 5 min con vídeo activo |
| 5 | Sin internet, solo router local | Bloquear WAN de la cámara en el router (por MAC o política parental), **no** cambiar firmware; confirmar que la cámara sigue en Wi-Fi | Abrir la app oficial para ver si falla; analizar RTSP; capturar «5» | 5 min mientras se intenta ver vídeo |

Si no puedes cortar internet solo a la cámara, no uses el escenario 5 como prueba concluyente; anótalo como limitación.

### 5.2 Ajustes de Wireshark

1. Captura en la interfaz del router/punto de acceso con espejo de puerto o en modo monitor. Evita capturar tráfico de dispositivos ajenos.
2. Filtro de captura: `host 192.168.1.50` (sustituye por la IP real de la cámara).
3. Filtros de visualización útiles:
   - DNS: `dns`
   - Consultas DNS de la cámara: `dns && ip.src == 192.168.1.50`
   - Nuevas conexiones TCP salientes: `tcp.flags.syn == 1 && tcp.flags.ack == 0 && ip.src == 192.168.1.50`
   - TLS/SNI: `tls.handshake.extensions_server_name`
   - ONVIF/RTSP: `rtsp || http || http2 || tcp.port == 3702 || udp.port == 3702`
4. No intentes descifrar TLS ni extraer credenciales. Solo se registran destinos, puertos, nombres DNS y patrones de conexión.
5. Guardar un `.pcapng` por escenario con nombre `escenario1.pcapng`, etc., fuera del teléfono.

### 5.3 Qué registrar en cada escenario

- IPs y puertos externos contactados por la cámara (excluir el propio router y broadcast).
- Nombres DNS consultados y su frecuencia.
- Conexiones TCP nuevas durante el vídeo activo frente a reposo.
- Si la cámara sigue respondiendo en RTSP/ONVIF cuando se bloquea WAN (escenario 5).
- Si la app oficial deja de funcionar sin internet y qué servicios locales siguen activos.
- Cambios en presencia BLE antes/después de configurar.

### 5.4 Cómo interpreta CamProbe la nube

- Si RTSP está **Confirmado** y en el escenario 5 el servidor RTSP local **respondió**, CamProbe muestra **Ruta local probable (según escenario declarado)**. Es una inferencia: falta confirmar autenticación, códecs y que la app oficial no dependa de la nube.
- En cualquier otro caso muestra **Inconcluso: requiere captura externa**.
- Nunca muestra «dependencia de nube confirmada» porque la app no puede demostrarlo por sí sola.

## 6. Cómo responder a las preguntas de ingeniería

| Pregunta | Evidencia necesaria | Cómo se obtiene |
|---|---|---|
| ¿Vídeo directo por red local? | RTSP confirmado con SDP de vídeo o flujo equivalente; reproducción con cliente RTSP | CamProbe (OPTIONS/DESCRIBE) + prueba con VLC/FFmpeg en PC |
| ¿RTSP disponible? | Respuesta `RTSP/1.0`, no solo puerto 554 | CamProbe; confirmar con OPTIONS y DESCRIBE |
| ¿ONVIF disponible? | ProbeMatch WS-Discovery o SOAP ONVIF; GetCapabilities con Media/PTZ | CamProbe + credenciales ONVIF autorizadas si aplica |
| ¿Hay P2P propietario? | Captura de tráfico, dominios/servidores P2P, protocolo bidireccional | Wireshark/router; CamProbe solo señala puertos propietarios abiertos como indicio |
| ¿Autenticación en la nube requerida? | Sin internet la app oficial no funciona y/o la cámara contacta servicios de autenticación | Escenario 5 + captura DNS/TCP |
| ¿Funciona sin internet? | Servicios locales siguen disponibles y el vídeo local se reproduce en escenario 5 | CamProbe + cliente RTSP/ONVIF + captura |
| ¿Integración Android independiente viable? | RTSP/ONVIF confirmados y autenticación/códecs documentados | Fases 1-3; prototipo de reproducción local |
| ¿Firmware modificable? | Evitable si los protocolos estándar cubren el caso; si no, evaluar legalidad y riesgo | No se modifica firmware en este proyecto |
| ¿Análisis adicional? | Captura externa, DNS/DHCP del router, códecs, pruebas de aislamiento | Wireshark + router + PC |

## 7. Si no aparece RTSP ni ONVIF

No significa que la cámara no tenga vídeo local. Puede ocurrir que:

- Use un protocolo propietario o P2P que requiere coordinación con servidores de la nube.
- Exponga RTSP en un puerto no estándar o requiera una ruta concreta.
- Bloquee multicast (WS-Discovery) o use HTTPS con certificado propio y autenticación WS-Security.
- La app oficial use el canal BLE para configuración y un protocolo cifrado propietario para vídeo.

Pasos siguientes, sin atacar la cámara:

1. Capturar el tráfico de la app oficial en el router durante configuración y vídeo (Wireshark).
2. Revisar los logs DNS/DHCP del router para identificar dominios y endpoints.
3. Probar RTSP en los puertos abiertos con OPTIONS; solo probar DESCRIBE en rutas conocidas o descubiertas.
4. Si se obtiene una URL o protocolo documentado, añadirlo a la guía y repetir.
5. Evaluar alternativas legítimas: API local del fabricante, integración con ONVIF/RTSP, o sustitución de firmware solo si el usuario tiene autorización legal y asume el riesgo. CamProbe no flashea ni reinicia cámaras.

## 8. Evidencia y privacidad

- Exportar el informe JSON (estructurado) y HTML (legible/PDF) por cada dispositivo y sesión.
- Conservar las capturas Wireshark por separado; contienen tráfico de la red y deben protegerse.
- No incluir contraseñas, tokens, usuarios ONVIF ni capturas con datos personales en el repositorio.
- El informe de CamProbe incluye hipótesis explícitas y limitaciones; no sustituye la captura externa.
