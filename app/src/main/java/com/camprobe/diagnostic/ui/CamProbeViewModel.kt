package com.camprobe.diagnostic.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.camprobe.diagnostic.CamProbeApp
import com.camprobe.diagnostic.data.local.BleObservationEntity
import com.camprobe.diagnostic.data.local.CloudSnapshotEntity
import com.camprobe.diagnostic.data.local.DeviceEntity
import com.camprobe.diagnostic.data.local.FindingEntity
import com.camprobe.diagnostic.data.local.GattRecordEntity
import com.camprobe.diagnostic.data.local.ObservationEntity
import com.camprobe.diagnostic.data.local.PortResultEntity
import com.camprobe.diagnostic.data.local.SessionEntity
import com.camprobe.diagnostic.domain.model.AnalysisProgress
import com.camprobe.diagnostic.domain.model.BleDeviceInfo
import com.camprobe.diagnostic.domain.model.CloudScenario
import com.camprobe.diagnostic.domain.model.GattCharacteristicData
import com.camprobe.diagnostic.domain.model.NetworkScanProgress
import com.camprobe.diagnostic.domain.model.OnvifCredentials
import com.camprobe.diagnostic.report.DiagnosticReport
import com.camprobe.diagnostic.scanner.BleScanner
import com.camprobe.diagnostic.util.PortParseResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScanUiState(
    val bleScanning: Boolean = false,
    val networkScanning: Boolean = false,
    val networkProgress: NetworkScanProgress? = null,
    val analyzingDeviceId: Long? = null,
    val analysisProgress: AnalysisProgress? = null,
    val gattAddress: String? = null,
    val gattStatus: String? = null,
    val capturingCloud: Boolean = false
) {
    val isBusy: Boolean
        get() = bleScanning || networkScanning || analyzingDeviceId != null || gattAddress != null || capturingCloud
}

@OptIn(ExperimentalCoroutinesApi::class)
class CamProbeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CamProbeApp
    private val repo = app.container.repository
    private val bleScanner: BleScanner = app.container.bleScanner
    val settings = app.container.settings

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    private val _selectedDeviceId = MutableStateFlow<Long?>(null)
    val selectedDeviceId: StateFlow<Long?> = _selectedDeviceId.asStateFlow()

    private val _scan = MutableStateFlow(ScanUiState())
    val scan: StateFlow<ScanUiState> = _scan.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val authorizedUse: StateFlow<Boolean> = settings.authorizedUse
    val tcpPortsCsv: StateFlow<String> = settings.tcpPortsCsv
    val tcpTimeoutMs: StateFlow<Int> = settings.tcpTimeoutMs

    val sessions: StateFlow<List<SessionEntity>> = repo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSession: StateFlow<SessionEntity?> = _activeSessionId
        .filterNotNull()
        .flatMapLatest { repo.observeSession(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val devices: StateFlow<List<DeviceEntity>> = _activeSessionId
        .filterNotNull()
        .flatMapLatest { repo.observeDevices(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedDevice: StateFlow<DeviceEntity?> = combine(devices, _selectedDeviceId) { list, id ->
        list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val bleObservations: StateFlow<List<BleObservationEntity>> = _activeSessionId
        .filterNotNull()
        .flatMapLatest { repo.observeBle(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessionPorts: StateFlow<List<PortResultEntity>> = _activeSessionId
        .filterNotNull()
        .flatMapLatest { repo.observeSessionPorts(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessionFindings: StateFlow<List<FindingEntity>> = _activeSessionId
        .filterNotNull()
        .flatMapLatest { repo.observeSessionFindings(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cloudSnapshots: StateFlow<List<CloudSnapshotEntity>> = _activeSessionId
        .filterNotNull()
        .flatMapLatest { repo.observeCloud(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val observations: StateFlow<List<ObservationEntity>> = _activeSessionId
        .filterNotNull()
        .flatMapLatest { repo.observeObservations(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val id = repo.ensureActiveSession()
            _activeSessionId.value = id
            val saved = settings.lastSelectedDeviceId
            if (saved != null && repo.deviceOnce(saved)?.sessionId == id) {
                _selectedDeviceId.value = saved
            }
        }
    }

    fun postMessage(message: String) {
        _message.value = message
    }

    fun clearMessage() {
        _message.value = null
    }

    private suspend fun requireSession(): Long {
        _activeSessionId.value?.let { return it }
        val id = repo.ensureActiveSession()
        _activeSessionId.value = id
        return id
    }

    fun selectDevice(id: Long?) {
        _selectedDeviceId.value = id
        settings.lastSelectedDeviceId = id
    }

    fun startNewSession() {
        viewModelScope.launch {
            if (_scan.value.isBusy) {
                postMessage("Espera a que termine la operación en curso antes de iniciar otra sesión.")
                return@launch
            }
            val id = repo.startNewSession()
            _selectedDeviceId.value = null
            _activeSessionId.value = id
            postMessage("Nueva sesión iniciada. Los escaneos anteriores quedan guardados en el historial.")
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            if (_scan.value.isBusy) {
                postMessage("Espera a que termine la operación en curso.")
                return@launch
            }
            val id = repo.clearAllData()
            _selectedDeviceId.value = null
            _activeSessionId.value = id
            postMessage("Datos locales borrados. Se creó una sesión nueva.")
        }
    }

    fun setAuthorizedUse(value: Boolean) {
        settings.setAuthorizedUse(value)
    }

    fun saveTcpPorts(csv: String): PortParseResult {
        val result = settings.saveTcpPorts(csv)
        if (result.error == null) postMessage("Lista de puertos guardada (${result.ports.size} puertos TCP).")
        return result
    }

    fun resetTcpPorts() {
        settings.resetTcpPorts()
        postMessage("Lista de puertos restaurada por defecto.")
    }

    fun saveTcpTimeout(ms: Int) {
        settings.saveTcpTimeout(ms)
        postMessage("Tiempo de espera TCP guardado: ${settings.tcpTimeoutMs.value} ms.")
    }

    fun startBleScan() {
        if (!settings.authorizedUse.value) {
            postMessage("Confirma primero en Ajustes que solo analizarás dispositivos y redes propios o autorizados.")
            return
        }
        if (_scan.value.isBusy) {
            postMessage("Ya hay una operación en curso.")
            return
        }
        _scan.update { it.copy(bleScanning = true) }
        viewModelScope.launch {
            val sessionId = try {
                requireSession()
            } catch (e: Exception) {
                _scan.update { it.copy(bleScanning = false) }
                postMessage("No se pudo iniciar la sesión: ${e.message ?: "error"}")
                return@launch
            }
            val listener = object : BleScanner.ScanListener {
                override fun onDevice(device: BleDeviceInfo) {
                    viewModelScope.launch {
                        try {
                            repo.recordBleDevice(sessionId, device)
                        } catch (e: Exception) {
                            postMessage("No se pudo guardar el dispositivo BLE: ${e.message ?: "error"}")
                        }
                    }
                }

                override fun onFinished() {
                    viewModelScope.launch {
                        try {
                            val missing = repo.finishBleScan(sessionId)
                            val suffix = if (missing > 0) " $missing dispositivo(s) de la sesión anterior ya no aparecen." else ""
                            postMessage("Escaneo BLE finalizado.$suffix")
                        } catch (e: Exception) {
                            postMessage("Escaneo BLE finalizado, pero no se pudo comparar con la sesión anterior.")
                        } finally {
                            _scan.update { it.copy(bleScanning = false) }
                        }
                    }
                }

                override fun onError(message: String) {
                    viewModelScope.launch {
                        _scan.update { it.copy(bleScanning = false) }
                        postMessage(message)
                    }
                }
            }
            try {
                bleScanner.startScan(15_000L, listener)
            } catch (e: Exception) {
                _scan.update { it.copy(bleScanning = false) }
                postMessage("No se pudo iniciar el escaneo BLE: ${e.message ?: "error"}")
            }
        }
    }

    fun stopBleScan() {
        bleScanner.stopScan()
    }

    fun scanLocalNetwork() {
        if (!settings.authorizedUse.value) {
            postMessage("Confirma primero en Ajustes que solo analizarás dispositivos y redes propios o autorizados.")
            return
        }
        if (_scan.value.isBusy) {
            postMessage("Ya hay una operación en curso.")
            return
        }
        _scan.update { it.copy(networkScanning = true, networkProgress = NetworkScanProgress(0, 0, 0, "Preparando descubrimiento…")) }
        viewModelScope.launch {
            try {
                val sessionId = requireSession()
                val result = repo.scanLocalNetwork(sessionId) { progress ->
                    _scan.update { if (it.networkScanning) it.copy(networkProgress = progress) else it }
                }
                result.onSuccess { discovery ->
                    val list = repo.devicesOnce(sessionId)
                    if (_selectedDeviceId.value == null) {
                        list.firstOrNull { it.localIp != null }?.let { selectDevice(it.id) }
                    }
                    val onvifCount = discovery.hosts.count { it.onvifDiscovered }
                    postMessage("Descubrimiento completado: ${discovery.hosts.size} dispositivo(s) local(es), $onvifCount con anuncio ONVIF.")
                }.onFailure { e ->
                    postMessage(e.message ?: "No se pudo completar el descubrimiento local.")
                }
            } catch (e: Exception) {
                postMessage("No se pudo completar el descubrimiento local: ${e.message ?: "error"}")
            } finally {
                _scan.update { it.copy(networkScanning = false, networkProgress = null) }
            }
        }
    }

    fun analyzeDevice(deviceId: Long, credentials: OnvifCredentials? = null) {
        if (!settings.authorizedUse.value) {
            postMessage("Confirma primero en Ajustes que solo analizarás dispositivos y redes propios o autorizados.")
            return
        }
        if (_scan.value.isBusy) {
            postMessage("Ya hay una operación en curso.")
            return
        }
        _scan.update { it.copy(analyzingDeviceId = deviceId, analysisProgress = AnalysisProgress("Iniciando análisis…", 0f)) }
        viewModelScope.launch {
            try {
                val sessionId = requireSession()
                val device = repo.deviceOnce(deviceId)
                if (device == null) {
                    postMessage("El dispositivo ya no existe en esta sesión.")
                    return@launch
                }
                val result = repo.analyzeDevice(sessionId, deviceId, credentials) { progress ->
                    _scan.update { if (it.analyzingDeviceId == deviceId) it.copy(analysisProgress = progress) else it }
                }
                result.onSuccess {
                    selectDevice(deviceId)
                    postMessage("Análisis completado para ${device.friendlyName}. Revisa puertos, protocolos y confianza.")
                }.onFailure { e ->
                    postMessage("No se pudo analizar: ${e.message ?: "error desconocido"}")
                }
            } catch (e: Exception) {
                postMessage("No se pudo analizar: ${e.message ?: "error desconocido"}")
            } finally {
                _scan.update { if (it.analyzingDeviceId == deviceId) it.copy(analyzingDeviceId = null, analysisProgress = null) else it }
            }
        }
    }

    private fun clearGattReservation() {
        _scan.update { it.copy(gattAddress = null, gattStatus = null) }
    }

    fun connectGattForDevice(deviceId: Long) {
        if (!settings.authorizedUse.value) {
            postMessage("Confirma primero en Ajustes que solo analizarás dispositivos y redes propios o autorizados.")
            return
        }
        if (_scan.value.isBusy) {
            postMessage("Ya hay una operación en curso.")
            return
        }
        _scan.update { it.copy(gattAddress = "…", gattStatus = "Preparando conexión…") }
        viewModelScope.launch {
            try {
                val device = repo.deviceOnce(deviceId)
                if (device == null) {
                    clearGattReservation()
                    postMessage("El dispositivo no existe.")
                    return@launch
                }
                val address = device.bluetoothId
                if (address == null) {
                    clearGattReservation()
                    postMessage("Este perfil no tiene identificador Bluetooth. Puedes añadirlo editando el dispositivo.")
                    return@launch
                }
                connectGattInternal(device.sessionId, deviceId, address, alreadyReserved = true)
            } catch (e: Exception) {
                clearGattReservation()
                postMessage("No se pudo preparar la conexión GATT: ${e.message ?: "error"}")
            }
        }
    }

    fun connectGattByBleAddress(sessionId: Long, address: String) {
        if (!settings.authorizedUse.value) {
            postMessage("Confirma primero en Ajustes que solo analizarás dispositivos y redes propios o autorizados.")
            return
        }
        if (_scan.value.isBusy) {
            postMessage("Ya hay una operación en curso.")
            return
        }
        _scan.update { it.copy(gattAddress = "…", gattStatus = "Preparando conexión…") }
        viewModelScope.launch {
            try {
                val deviceId = repo.findDeviceIdByBluetooth(sessionId, address)
                if (deviceId == null) {
                    clearGattReservation()
                    postMessage("No se encontró el perfil BLE para $address. Vuelve a escanear.")
                    return@launch
                }
                connectGattInternal(sessionId, deviceId, address, alreadyReserved = true)
            } catch (e: Exception) {
                clearGattReservation()
                postMessage("No se pudo preparar la conexión GATT: ${e.message ?: "error"}")
            }
        }
    }

    private fun connectGattInternal(sessionId: Long, deviceId: Long, address: String, alreadyReserved: Boolean = false) {
        if (!alreadyReserved) {
            if (_scan.value.isBusy) {
                postMessage("Ya hay una operación en curso.")
                return
            }
            _scan.update { it.copy(gattAddress = "…", gattStatus = "Preparando conexión…") }
        }
        _scan.update { it.copy(gattAddress = address, gattStatus = "Conectando a $address…") }
        val listener = object : BleScanner.GattListener {
            override fun onProgress(message: String) {
                _scan.update { it.copy(gattStatus = message) }
            }

            override fun onComplete(records: List<GattCharacteristicData>, warning: String?) {
                viewModelScope.launch {
                    try {
                        repo.saveGattRecords(sessionId, deviceId, address, records, warning)
                        selectDevice(deviceId)
                        val base = "GATT guardado (${records.size} característica(s))"
                        postMessage(if (warning.isNullOrBlank()) "$base." else "$base, con aviso: $warning")
                    } catch (e: Exception) {
                        postMessage("No se pudieron guardar los registros GATT: ${e.message ?: "error"}")
                    } finally {
                        clearGattReservation()
                    }
                }
            }

            override fun onError(message: String) {
                viewModelScope.launch {
                    clearGattReservation()
                    postMessage(message)
                }
            }
        }
        try {
            bleScanner.connectAndEnumerate(address, listener)
        } catch (e: Exception) {
            clearGattReservation()
            postMessage("No se pudo iniciar la conexión GATT: ${e.message ?: "error"}")
        }
    }

    fun captureCloudSnapshot(deviceId: Long, scenario: CloudScenario, domains: String, note: String) {
        if (!settings.authorizedUse.value) {
            postMessage("Confirma primero en Ajustes que solo analizarás dispositivos y redes propios o autorizados.")
            return
        }
        if (_scan.value.isBusy) {
            postMessage("Ya hay una operación en curso.")
            return
        }
        _scan.update { it.copy(capturingCloud = true) }
        viewModelScope.launch {
            try {
                val sessionId = requireSession()
                val result = repo.captureCloudSnapshot(sessionId, deviceId, scenario, domains, note)
                result.onSuccess {
                    postMessage("Instantánea guardada para '${scenario.shortLabel}'.")
                }.onFailure { e ->
                    postMessage("No se pudo capturar la instantánea: ${e.message ?: "error"}")
                }
            } catch (e: Exception) {
                postMessage("No se pudo capturar la instantánea: ${e.message ?: "error"}")
            } finally {
                _scan.update { it.copy(capturingCloud = false) }
            }
        }
    }

    suspend fun findDeviceIdByBluetooth(sessionId: Long, address: String): Long? =
        repo.findDeviceIdByBluetooth(sessionId, address)

    fun updateDevice(device: DeviceEntity) {
        if (_scan.value.isBusy) {
            postMessage("Espera a que termine la operación en curso antes de editar el perfil.")
            return
        }
        viewModelScope.launch {
            try {
                repo.updateDevice(device)
                postMessage("Perfil actualizado.")
            } catch (e: Exception) {
                postMessage("No se pudo actualizar el perfil: ${e.message ?: "error"}")
            }
        }
    }

    suspend fun buildReport(sessionId: Long, deviceId: Long?): Result<DiagnosticReport> =
        repo.buildReport(sessionId, deviceId)

    fun devicesForSession(sessionId: Long): Flow<List<DeviceEntity>> = repo.observeDevices(sessionId)
    fun portsForDevice(deviceId: Long): Flow<List<PortResultEntity>> = repo.observePorts(deviceId)
    fun findingsForDevice(deviceId: Long): Flow<List<FindingEntity>> = repo.observeFindings(deviceId)
    fun gattForDevice(deviceId: Long): Flow<List<GattRecordEntity>> = repo.observeGatt(deviceId)
    fun cloudForSession(sessionId: Long): Flow<List<CloudSnapshotEntity>> = repo.observeCloud(sessionId)
    fun observationsForSession(sessionId: Long): Flow<List<ObservationEntity>> = repo.observeObservations(sessionId)
    fun portsForSession(sessionId: Long): Flow<List<PortResultEntity>> = repo.observeSessionPorts(sessionId)
    fun findingsForSession(sessionId: Long): Flow<List<FindingEntity>> = repo.observeSessionFindings(sessionId)
    fun bleForSession(sessionId: Long): Flow<List<BleObservationEntity>> = repo.observeBle(sessionId)
    fun sessionFlow(sessionId: Long): Flow<SessionEntity?> = repo.observeSession(sessionId)
    fun deviceForId(deviceId: Long): Flow<DeviceEntity?> = repo.observeDevice(deviceId)

    override fun onCleared() {
        super.onCleared()
        bleScanner.close()
    }
}
