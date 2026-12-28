package com.camprobe.diagnostic.scanner

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.camprobe.diagnostic.domain.model.BleDeviceInfo
import com.camprobe.diagnostic.domain.model.GattCharacteristicData
import com.camprobe.diagnostic.domain.model.GattEventData
import com.camprobe.diagnostic.util.Formatters
import java.util.UUID

class BleScanner(context: Context) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(BluetoothManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    interface ScanListener {
        fun onDevice(device: BleDeviceInfo)
        fun onFinished()
        fun onError(message: String)
    }

    interface GattListener {
        fun onProgress(message: String)
        fun onComplete(records: List<GattCharacteristicData>, events: List<GattEventData>, warning: String?)
        fun onError(message: String)
    }

    private var scanning = false
    private var scanCallback: ScanCallback? = null
    private var scanListener: ScanListener? = null
    private var scanTimeout: Runnable? = null
    private val lastEmitted = mutableMapOf<String, Long>()

    private var gatt: BluetoothGatt? = null
    private var gattListener: GattListener? = null
    private var gattRecords = mutableListOf<GattCharacteristicData>()
    private var gattEvents = mutableListOf<GattEventData>()
    private var gattCharacteristics = mutableListOf<BluetoothGattCharacteristic>()
    private var gattReadQueue = ArrayDeque<Int>()
    private var gattSubQueue = ArrayDeque<Int>()
    private var gattCurrentRead: Int? = null
    private var gattCurrentSub: Int? = null
    private var gattSubscribeNotifications = true
    private var gattObserveMs = 3500L
    private var gattNotifyFinish: Runnable? = null
    private var gattFinished = false
    private var gattTimeout: Runnable? = null

    val isBluetoothEnabled: Boolean
        get() = try {
            manager?.adapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }

    val isSupported: Boolean
        get() = manager?.adapter != null

    @SuppressLint("MissingPermission")
    fun startScan(durationMs: Long, listener: ScanListener) {
        synchronized(this) {
            if (scanning) {
                listener.onError("Ya hay un escaneo BLE en curso.")
                return
            }
            val adapter: BluetoothAdapter? = manager?.adapter
            if (adapter == null) {
                listener.onError("Este dispositivo no tiene adaptador Bluetooth.")
                return
            }
            if (!isBluetoothEnabled) {
                listener.onError("Bluetooth está desactivado o faltan permisos para usarlo.")
                return
            }
            val scanner: BluetoothLeScanner? = try {
                adapter.bluetoothLeScanner
            } catch (e: SecurityException) {
                null
            }
            if (scanner == null) {
                listener.onError("No se pudo obtener el escáner BLE. Revisa los permisos de Bluetooth.")
                return
            }
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    handleScanResult(result)
                }

                override fun onBatchScanResults(results: MutableList<ScanResult>) {
                    results.forEach { handleScanResult(it) }
                }

                override fun onScanFailed(errorCode: Int) {
                    val message = when (errorCode) {
                        ScanCallback.SCAN_FAILED_ALREADY_STARTED -> "El escaneo BLE ya estaba iniciado."
                        ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "No se pudo registrar la aplicación para BLE."
                        ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED -> "El escaneo BLE no está soportado en este dispositivo."
                        ScanCallback.SCAN_FAILED_INTERNAL_ERROR -> "Error interno del escáner BLE."
                        ScanCallback.SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES -> "Recursos BLE agotados. Cierra otras apps que usen Bluetooth."
                        ScanCallback.SCAN_FAILED_SCANNING_TOO_FREQUENTLY -> "Demasiados escaneos seguidos. Espera unos segundos."
                        6 -> "Demasiados resultados BLE filtrados."
                        7 -> "Android no permite escanear BLE en segundo plano."
                        else -> "Fallo de escaneo BLE (código $errorCode)."
                    }
                    finishScan(error = message)
                }
            }
            scanCallback = callback
            scanListener = listener
            lastEmitted.clear()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setReportDelay(0L)
                .build()
            val filters = listOf(ScanFilter.Builder().build())
            try {
                scanner.startScan(filters, settings, callback)
                scanning = true
                val timeout = Runnable { finishScan(null) }
                scanTimeout = timeout
                mainHandler.postDelayed(timeout, durationMs)
            } catch (e: SecurityException) {
                scanCallback = null
                scanListener = null
                listener.onError("Faltan permisos de Bluetooth para escanear.")
            } catch (e: Exception) {
                scanCallback = null
                scanListener = null
                listener.onError("No se pudo iniciar el escaneo BLE: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        finishScan(null)
    }

    @SuppressLint("MissingPermission")
    private fun finishScan(error: String?) {
        val callback: ScanCallback?
        val listener: ScanListener?
        synchronized(this) {
            if (!scanning && scanCallback == null) return
            scanning = false
            callback = scanCallback
            listener = scanListener
            scanCallback = null
            scanListener = null
            scanTimeout?.let { mainHandler.removeCallbacks(it) }
            scanTimeout = null
        }
        if (callback != null) {
            try {
                manager?.adapter?.bluetoothLeScanner?.stopScan(callback)
            } catch (_: Exception) {
            }
        }
        if (listener != null) {
            if (error != null) listener.onError(error) else listener.onFinished()
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        val device: BluetoothDevice = result.device
        val address = try {
            device.address ?: "??"
        } catch (_: SecurityException) {
            "??"
        }
        val now = System.currentTimeMillis()
        synchronized(this) {
            val last = lastEmitted[address] ?: 0L
            if (now - last < 350L) return
            lastEmitted[address] = now
        }
        val record = result.scanRecord
        val name = try {
            record?.deviceName?.takeIf { it.isNotBlank() } ?: device.name?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            record?.deviceName
        }
        val manufacturerData = record?.manufacturerSpecificData?.let { data ->
            (0 until data.size()).joinToString("; ") { i ->
                "%04X: %s".format(data.keyAt(i), Formatters.bytesHex(data.valueAt(i) ?: ByteArray(0), 32))
            }.ifBlank { null }
        }
        val serviceUuids = record?.serviceUuids?.joinToString(", ") { it.uuid.toString() }?.ifBlank { null }
        val info = BleDeviceInfo(
            address = address,
            name = name,
            rssi = result.rssi,
            manufacturerData = manufacturerData,
            serviceUuids = serviceUuids,
            connectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.isConnectable else false
        )
        val listener = synchronized(this) { scanListener }
        listener?.onDevice(info)
    }

    @SuppressLint("MissingPermission")
    fun connectAndEnumerate(
        address: String,
        listener: GattListener,
        subscribeNotifications: Boolean = true,
        observeNotificationsMs: Long = 3500L
    ) {
        val adapter = manager?.adapter
        if (adapter == null) {
            listener.onError("Este dispositivo no tiene adaptador Bluetooth.")
            return
        }
        if (!isBluetoothEnabled) {
            listener.onError("Bluetooth está desactivado o faltan permisos para usarlo.")
            return
        }
        synchronized(this) {
            if (gatt != null) {
                listener.onError("Ya hay una conexión GATT en curso.")
                return
            }
            gattListener = listener
            gattRecords = mutableListOf()
            gattEvents = mutableListOf()
            gattCharacteristics = mutableListOf()
            gattReadQueue = ArrayDeque()
            gattSubQueue = ArrayDeque()
            gattCurrentRead = null
            gattCurrentSub = null
            gattSubscribeNotifications = subscribeNotifications
            gattObserveMs = observeNotificationsMs
            gattNotifyFinish = null
            gattFinished = false
            gattEvents.add(GattEventData(type = "CONNECTING", detail = "Iniciando conexión a $address"))
        }
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: Exception) {
            listener.onError("Dirección Bluetooth no válida: $address")
            return
        }
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    synchronized(this@BleScanner) {
                        gattEvents.add(GattEventData(type = "ERROR", detail = "Conexión GATT fallida (estado $status)"))
                    }
                    finishGatt(error = "Conexión GATT fallida (estado $status).")
                    return
                }
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        synchronized(this@BleScanner) {
                            gattEvents.add(GattEventData(type = "CONNECTED", detail = "Conectado a ${g.device.address}"))
                        }
                        listener.onProgress("Conectado. Descubriendo servicios GATT…")
                        try {
                            if (!g.discoverServices()) finishGatt(error = "No se pudo iniciar el descubrimiento de servicios GATT.")
                        } catch (e: SecurityException) {
                            finishGatt(error = "Faltan permisos de Bluetooth para descubrir servicios.")
                        }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        synchronized(this@BleScanner) {
                            gattEvents.add(GattEventData(type = "DISCONNECTED", detail = "Conexión GATT cerrada"))
                        }
                        if (!gattFinished) {
                            finishGatt(error = if (gattRecords.isEmpty()) "El dispositivo se desconectó antes de descubrir servicios." else null)
                        }
                    }
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    synchronized(this@BleScanner) {
                        gattEvents.add(GattEventData(type = "ERROR", detail = "Descubrimiento de servicios fallido (estado $status)"))
                    }
                    finishGatt(error = "Descubrimiento de servicios fallido (estado $status).")
                    return
                }
                try {
                    buildGattRecords(g)
                    synchronized(this@BleScanner) {
                        gattEvents.add(GattEventData(type = "SERVICES_DISCOVERED", detail = "${gattRecords.size} característica(s) en ${g.services.orEmpty().size} servicio(s)"))
                    }
                    startNextGattRead(g)
                } catch (e: SecurityException) {
                    finishGatt(error = "Faltan permisos de Bluetooth para leer características GATT.")
                } catch (e: Exception) {
                    finishGatt(error = "Error enumerando GATT: ${e.message ?: e.javaClass.simpleName}")
                }
            }

            @Deprecated("Deprecated in API 33; se mantiene para Android 10-12.")
            override fun onCharacteristicRead(
                g: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                @Suppress("DEPRECATION")
                val value = characteristic.value ?: ByteArray(0)
                handleGattRead(g, status, value)
            }

            override fun onCharacteristicRead(
                g: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                handleGattRead(g, status, value)
            }

            override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                handleDescriptorWrite(g, descriptor, status)
            }

            @Deprecated("Deprecated in API 33; se mantiene para Android 4.3-12.")
            override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                @Suppress("DEPRECATION")
                val value = characteristic.value ?: ByteArray(0)
                handleGattNotification(characteristic, value)
            }

            override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
                handleGattNotification(characteristic, value)
            }
        }
        try {
            val connection = device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
            if (connection == null) {
                listener.onError("No se pudo iniciar la conexión GATT.")
                return
            }
            synchronized(this) {
                gatt = connection
                val timeout = Runnable { finishGatt(error = "Tiempo de espera agotado enumerando GATT.") }
                gattTimeout = timeout
                mainHandler.postDelayed(timeout, 20_000L)
            }
            listener.onProgress("Conectando a $address…")
        } catch (e: SecurityException) {
            synchronized(this) { gattListener = null }
            listener.onError("Faltan permisos de Bluetooth para conectar.")
        } catch (e: Exception) {
            synchronized(this) { gattListener = null }
            listener.onError("No se pudo conectar: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildGattRecords(g: BluetoothGatt) {
        gattRecords = mutableListOf()
        gattCharacteristics = mutableListOf()
        gattReadQueue = ArrayDeque()
        gattSubQueue = ArrayDeque()
        for (service in g.services.orEmpty()) {
            for (characteristic in service.characteristics.orEmpty()) {
                val props = characteristic.properties
                val readable = props and BluetoothGattCharacteristic.PROPERTY_READ != 0
                val writable = props and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                val notifiable = props and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                val cccdPresent = characteristic.getDescriptor(CCCD_UUID) != null
                val descriptors = characteristic.descriptors.orEmpty().map { it.uuid.toString() }
                val record = GattCharacteristicData(
                    serviceUuid = service.uuid.toString(),
                    characteristicUuid = characteristic.uuid.toString(),
                    properties = propertiesLabel(props),
                    readable = readable,
                    writable = writable,
                    notifiable = notifiable,
                    cccdPresent = cccdPresent,
                    value = null,
                    descriptors = descriptors
                )
                if (descriptors.isNotEmpty()) {
                    gattEvents.add(
                        GattEventData(
                            type = "DESCRIPTORS",
                            characteristicUuid = characteristic.uuid.toString(),
                            detail = descriptors.joinToString(", ")
                        )
                    )
                }
                gattRecords.add(record)
                gattCharacteristics.add(characteristic)
                if (readable) gattReadQueue.add(gattRecords.lastIndex)
                if (gattSubscribeNotifications && notifiable && cccdPresent) gattSubQueue.add(gattRecords.lastIndex)
            }
        }
        if (gattRecords.isEmpty()) {
            finishGatt(error = "El dispositivo no anunció servicios GATT.")
        }
    }

    @SuppressLint("MissingPermission")
    private fun startNextGattRead(g: BluetoothGatt) {
        if (gattFinished) return
        val nextIndex = gattReadQueue.removeFirstOrNull()
        if (nextIndex == null) {
            startNextGattSubscription(g)
            return
        }
        gattCurrentRead = nextIndex
        val characteristic = gattCharacteristics.getOrNull(nextIndex)
        if (characteristic == null) {
            startNextGattRead(g)
            return
        }
        val started = try {
            g.readCharacteristic(characteristic)
        } catch (e: SecurityException) {
            finishGatt(error = "Faltan permisos para leer características GATT.")
            return
        }
        if (!started) {
            gattRecords[nextIndex] = gattRecords[nextIndex].copy(value = "No se pudo iniciar la lectura")
            gattCurrentRead = null
            startNextGattRead(g)
        }
    }

    private fun handleGattRead(g: BluetoothGatt, status: Int, value: ByteArray) {
        val index = gattCurrentRead
        if (index != null && index in gattRecords.indices) {
            val text = if (status == BluetoothGatt.GATT_SUCCESS && value.isNotEmpty()) {
                Formatters.printableOrHex(value, 64)
            } else if (status == BluetoothGatt.GATT_SUCCESS) {
                "(vacío)"
            } else {
                "Lectura fallida (estado $status)"
            }
            gattRecords[index] = gattRecords[index].copy(value = text)
            gattEvents.add(
                GattEventData(
                    type = if (status == BluetoothGatt.GATT_SUCCESS) "READ" else "READ_ERROR",
                    characteristicUuid = gattRecords[index].characteristicUuid,
                    value = text,
                    detail = if (status == BluetoothGatt.GATT_SUCCESS) "Lectura de característica" else "Error de lectura (estado $status)"
                )
            )
        }
        gattCurrentRead = null
        startNextGattRead(g)
    }

    @SuppressLint("MissingPermission")
    private fun startNextGattSubscription(g: BluetoothGatt) {
        if (gattFinished) return
        val nextIndex = gattSubQueue.removeFirstOrNull()
        if (nextIndex == null) {
            val wait = Runnable {
                finishGatt(error = null)
            }
            gattNotifyFinish = wait
            mainHandler.postDelayed(wait, gattObserveMs)
            gattEvents.add(GattEventData(type = "NOTIFY_WAIT", detail = "Esperando notificaciones ${gattObserveMs} ms"))
            return
        }
        val characteristic = gattCharacteristics.getOrNull(nextIndex)
        val descriptor = characteristic?.getDescriptor(CCCD_UUID)
        if (characteristic == null || descriptor == null) {
            startNextGattSubscription(g)
            return
        }
        gattCurrentSub = nextIndex
        val enableValue = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }
        val okNotification = try {
            g.setCharacteristicNotification(characteristic, true)
        } catch (_: SecurityException) {
            finishGatt(error = "Faltan permisos para suscribirse a notificaciones GATT.")
            return
        }
        if (!okNotification) {
            gattEvents.add(GattEventData(type = "SUBSCRIBE_ERROR", characteristicUuid = characteristic.uuid.toString(), detail = "setCharacteristicNotification devolvió false"))
            gattCurrentSub = null
            startNextGattSubscription(g)
            return
        }
        val writeStarted: Boolean = try {
            val started: Boolean
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                started = g.writeDescriptor(descriptor, enableValue) == android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = enableValue
                @Suppress("DEPRECATION")
                started = g.writeDescriptor(descriptor)
            }
            started
        } catch (_: SecurityException) {
            finishGatt(error = "Faltan permisos para suscribirse a notificaciones GATT.")
            return
        }
        if (!writeStarted) {
            gattEvents.add(GattEventData(type = "SUBSCRIBE_ERROR", characteristicUuid = characteristic.uuid.toString(), detail = "No se pudo iniciar la escritura del CCCD"))
            gattCurrentSub = null
            startNextGattSubscription(g)
        }
    }

    private fun handleDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
        val index = gattCurrentSub
        val charUuid = index?.let { gattRecords.getOrNull(it)?.characteristicUuid }
        gattEvents.add(
            GattEventData(
                type = if (status == BluetoothGatt.GATT_SUCCESS) "SUBSCRIBED" else "SUBSCRIBE_ERROR",
                characteristicUuid = charUuid,
                detail = "CCCD ${descriptor.uuid} " + if (status == BluetoothGatt.GATT_SUCCESS) "activado (estándar GATT)" else "falló (estado $status)"
            )
        )
        gattCurrentSub = null
        startNextGattSubscription(g)
    }

    private fun handleGattNotification(characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        val text = if (value.isNotEmpty()) Formatters.printableOrHex(value, 80) else "(vacío)"
        gattEvents.add(
            GattEventData(
                type = "NOTIFICATION",
                characteristicUuid = characteristic.uuid.toString(),
                value = text,
                detail = "Notificación recibida (${value.size} bytes)"
            )
        )
    }

    @SuppressLint("MissingPermission")
    private fun finishGatt(error: String?) {
        val listener: GattListener?
        val records: List<GattCharacteristicData>
        val events: List<GattEventData>
        val connection: BluetoothGatt?
        synchronized(this) {
            if (gattFinished) return
            gattFinished = true
            listener = gattListener
            gattListener = null
            records = gattRecords.toList()
            events = gattEvents.toList()
            connection = gatt
            gatt = null
            gattTimeout?.let { mainHandler.removeCallbacks(it) }
            gattTimeout = null
            gattNotifyFinish?.let { mainHandler.removeCallbacks(it) }
            gattNotifyFinish = null
        }
        try {
            connection?.disconnect()
            connection?.close()
        } catch (_: Exception) {
        }
        if (listener != null) {
            if (error != null && records.isEmpty()) listener.onError(error)
            else listener.onComplete(records, events, error)
        }
    }

    private fun propertiesLabel(props: Int): String {
        val list = mutableListOf<String>()
        if (props and BluetoothGattCharacteristic.PROPERTY_BROADCAST != 0) list.add("BROADCAST")
        if (props and BluetoothGattCharacteristic.PROPERTY_READ != 0) list.add("READ")
        if (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) list.add("WRITE_NO_RESPONSE")
        if (props and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) list.add("WRITE")
        if (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) list.add("NOTIFY")
        if (props and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) list.add("INDICATE")
        if (props and BluetoothGattCharacteristic.PROPERTY_SIGNED_WRITE != 0) list.add("SIGNED_WRITE")
        if (props and BluetoothGattCharacteristic.PROPERTY_EXTENDED_PROPS != 0) list.add("EXTENDED_PROPS")
        return list.joinToString(", ").ifBlank { "NINGUNA" }
    }

    fun close() {
        stopScan()
        finishGatt(error = "Conexión GATT cancelada.")
    }

    private companion object {
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
