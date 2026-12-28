package com.camprobe.diagnostic.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Update
    suspend fun update(session: SessionEntity)

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    suspend fun listAll(): List<SessionEntity>

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC LIMIT 1")
    suspend fun latest(): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeById(id: Long): Flow<SessionEntity?>

    @Query("SELECT COUNT(*) FROM sessions")
    suspend fun count(): Int
}

@Dao
interface DeviceDao {
    @Insert
    suspend fun insert(device: DeviceEntity): Long

    @Update
    suspend fun update(device: DeviceEntity)

    @Query("SELECT * FROM devices WHERE sessionId = :sessionId ORDER BY confidenceScore DESC, lastSeen DESC")
    fun observeBySession(sessionId: Long): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE sessionId = :sessionId ORDER BY confidenceScore DESC, lastSeen DESC")
    suspend fun listBySession(sessionId: Long): List<DeviceEntity>

    @Query("SELECT * FROM devices ORDER BY lastSeen DESC")
    suspend fun listAll(): List<DeviceEntity>

    @Query("SELECT * FROM devices ORDER BY lastSeen DESC")
    fun observeAll(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE id = :id")
    suspend fun getById(id: Long): DeviceEntity?

    @Query("SELECT * FROM devices WHERE id = :id")
    fun observeById(id: Long): Flow<DeviceEntity?>

    @Query("SELECT * FROM devices WHERE sessionId = :sessionId AND bluetoothId = :bluetoothId LIMIT 1")
    suspend fun findByBluetoothId(sessionId: Long, bluetoothId: String): DeviceEntity?

    @Query("SELECT * FROM devices WHERE sessionId = :sessionId AND localIp = :ip LIMIT 1")
    suspend fun findByIp(sessionId: Long, ip: String): DeviceEntity?

    @Query("DELETE FROM devices")
    suspend fun deleteAll()
}

@Dao
interface BleDao {
    @Insert
    suspend fun insert(observation: BleObservationEntity): Long

    @Update
    suspend fun update(observation: BleObservationEntity)

    @Query("SELECT * FROM ble_observations WHERE sessionId = :sessionId AND address = :address LIMIT 1")
    suspend fun find(sessionId: Long, address: String): BleObservationEntity?

    @Query("SELECT * FROM ble_observations WHERE sessionId = :sessionId ORDER BY rssi DESC")
    fun observeBySession(sessionId: Long): Flow<List<BleObservationEntity>>

    @Query("SELECT * FROM ble_observations WHERE sessionId = :sessionId")
    suspend fun listBySession(sessionId: Long): List<BleObservationEntity>

    @Query("SELECT * FROM ble_observations WHERE sessionId = :sessionId AND address = :address LIMIT 1")
    fun observeByAddress(sessionId: Long, address: String): Flow<BleObservationEntity?>
}

@Dao
interface PortDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(results: List<PortResultEntity>)

    @Query("SELECT * FROM port_results WHERE deviceId = :deviceId ORDER BY port ASC, transport ASC")
    fun observeByDevice(deviceId: Long): Flow<List<PortResultEntity>>

    @Query("SELECT * FROM port_results WHERE deviceId = :deviceId ORDER BY port ASC, transport ASC")
    suspend fun listByDevice(deviceId: Long): List<PortResultEntity>

    @Query("SELECT * FROM port_results WHERE sessionId = :sessionId ORDER BY deviceId, port ASC")
    fun observeBySession(sessionId: Long): Flow<List<PortResultEntity>>

    @Query("SELECT * FROM port_results WHERE sessionId = :sessionId")
    suspend fun listBySession(sessionId: Long): List<PortResultEntity>

    @Query("DELETE FROM port_results WHERE deviceId = :deviceId")
    suspend fun deleteForDevice(deviceId: Long)
}

@Dao
interface FindingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(findings: List<FindingEntity>)

    @Query("SELECT * FROM findings WHERE deviceId = :deviceId ORDER BY protocol ASC")
    fun observeByDevice(deviceId: Long): Flow<List<FindingEntity>>

    @Query("SELECT * FROM findings WHERE deviceId = :deviceId ORDER BY protocol ASC")
    suspend fun listByDevice(deviceId: Long): List<FindingEntity>

    @Query("SELECT * FROM findings WHERE sessionId = :sessionId ORDER BY deviceId, protocol ASC")
    fun observeBySession(sessionId: Long): Flow<List<FindingEntity>>

    @Query("SELECT * FROM findings WHERE sessionId = :sessionId")
    suspend fun listBySession(sessionId: Long): List<FindingEntity>

    @Query("DELETE FROM findings WHERE deviceId = :deviceId")
    suspend fun deleteForDevice(deviceId: Long)

    @Query("DELETE FROM findings WHERE deviceId = :deviceId AND protocol = :protocol")
    suspend fun deleteByProtocol(deviceId: Long, protocol: String)
}

@Dao
interface GattDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<GattRecordEntity>)

    @Query("SELECT * FROM gatt_records WHERE deviceId = :deviceId ORDER BY serviceUuid, characteristicUuid")
    fun observeByDevice(deviceId: Long): Flow<List<GattRecordEntity>>

    @Query("SELECT * FROM gatt_records WHERE deviceId = :deviceId ORDER BY serviceUuid, characteristicUuid")
    suspend fun listByDevice(deviceId: Long): List<GattRecordEntity>

    @Query("SELECT * FROM gatt_records WHERE sessionId = :sessionId")
    suspend fun listBySession(sessionId: Long): List<GattRecordEntity>

    @Query("DELETE FROM gatt_records WHERE deviceId = :deviceId")
    suspend fun deleteForDevice(deviceId: Long)
}

@Dao
interface CloudDao {
    @Insert
    suspend fun insert(snapshot: CloudSnapshotEntity): Long

    @Query("SELECT * FROM cloud_snapshots WHERE sessionId = :sessionId ORDER BY capturedAt DESC")
    fun observeBySession(sessionId: Long): Flow<List<CloudSnapshotEntity>>

    @Query("SELECT * FROM cloud_snapshots WHERE sessionId = :sessionId ORDER BY capturedAt DESC")
    suspend fun listBySession(sessionId: Long): List<CloudSnapshotEntity>

    @Query("SELECT * FROM cloud_snapshots WHERE deviceId = :deviceId ORDER BY capturedAt DESC")
    suspend fun listByDevice(deviceId: Long): List<CloudSnapshotEntity>
}

@Dao
interface ObservationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(observations: List<ObservationEntity>)

    @Insert
    suspend fun insert(observation: ObservationEntity): Long

    @Query("SELECT * FROM observations WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeBySession(sessionId: Long): Flow<List<ObservationEntity>>

    @Query("SELECT * FROM observations WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    suspend fun listBySession(sessionId: Long): List<ObservationEntity>

    @Query("SELECT * FROM observations WHERE deviceId = :deviceId ORDER BY timestamp DESC")
    suspend fun listByDevice(deviceId: Long): List<ObservationEntity>
}

@Dao
interface MaintenanceDao {
    @Query("DELETE FROM sessions")
    suspend fun deleteSessions()

    @Query("DELETE FROM devices")
    suspend fun deleteDevices()

    @Query("DELETE FROM ble_observations")
    suspend fun deleteBle()

    @Query("DELETE FROM port_results")
    suspend fun deletePorts()

    @Query("DELETE FROM findings")
    suspend fun deleteFindings()

    @Query("DELETE FROM gatt_records")
    suspend fun deleteGatt()

    @Query("DELETE FROM cloud_snapshots")
    suspend fun deleteCloud()

    @Query("DELETE FROM observations")
    suspend fun deleteObservations()
}


@Dao
interface QrDao {
    @Insert
    suspend fun insert(analysis: QrAnalysisEntity): Long

    @Query("SELECT * FROM qr_analyses WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeBySession(sessionId: Long): Flow<List<QrAnalysisEntity>>

    @Query("SELECT * FROM qr_analyses WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    suspend fun listBySession(sessionId: Long): List<QrAnalysisEntity>

    @Query("SELECT * FROM qr_analyses WHERE deviceId = :deviceId ORDER BY timestamp DESC")
    suspend fun listByDevice(deviceId: Long): List<QrAnalysisEntity>
}

@Dao
interface WifiDao {
    @Insert
    suspend fun insert(snapshot: WifiSnapshotEntity): Long

    @Query("SELECT * FROM wifi_snapshots WHERE sessionId = :sessionId ORDER BY capturedAt DESC")
    fun observeBySession(sessionId: Long): Flow<List<WifiSnapshotEntity>>

    @Query("SELECT * FROM wifi_snapshots WHERE sessionId = :sessionId ORDER BY capturedAt DESC")
    suspend fun listBySession(sessionId: Long): List<WifiSnapshotEntity>

    @Query("SELECT * FROM wifi_snapshots WHERE deviceId = :deviceId ORDER BY capturedAt DESC")
    suspend fun listByDevice(deviceId: Long): List<WifiSnapshotEntity>
}

@Dao
interface NetworkServiceDao {
    @Insert
    suspend fun insert(service: NetworkServiceEntity): Long

    @Insert
    suspend fun insertAll(services: List<NetworkServiceEntity>)

    @Query("SELECT * FROM network_services WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeBySession(sessionId: Long): Flow<List<NetworkServiceEntity>>

    @Query("SELECT * FROM network_services WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    suspend fun listBySession(sessionId: Long): List<NetworkServiceEntity>

    @Query("SELECT * FROM network_services WHERE deviceId = :deviceId ORDER BY timestamp DESC")
    suspend fun listByDevice(deviceId: Long): List<NetworkServiceEntity>

    @Query("DELETE FROM network_services WHERE sessionId = :sessionId AND source = :source")
    suspend fun deleteBySource(sessionId: Long, source: String)
}

@Dao
interface GattEventDao {
    @Insert
    suspend fun insert(event: GattEventEntity): Long

    @Insert
    suspend fun insertAll(events: List<GattEventEntity>)

    @Query("SELECT * FROM gatt_events WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeBySession(sessionId: Long): Flow<List<GattEventEntity>>

    @Query("SELECT * FROM gatt_events WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun listBySession(sessionId: Long): List<GattEventEntity>

    @Query("SELECT * FROM gatt_events WHERE deviceId = :deviceId ORDER BY timestamp ASC")
    suspend fun listByDevice(deviceId: Long): List<GattEventEntity>

    @Query("SELECT * FROM gatt_events WHERE address = :address ORDER BY timestamp ASC")
    suspend fun listByAddress(address: String): List<GattEventEntity>
}

@Dao
interface ConnectivityDao {
    @Insert
    suspend fun insert(scenario: ConnectivityScenarioEntity): Long

    @Query("SELECT * FROM connectivity_scenarios WHERE sessionId = :sessionId ORDER BY capturedAt DESC")
    fun observeBySession(sessionId: Long): Flow<List<ConnectivityScenarioEntity>>

    @Query("SELECT * FROM connectivity_scenarios WHERE sessionId = :sessionId ORDER BY capturedAt DESC")
    suspend fun listBySession(sessionId: Long): List<ConnectivityScenarioEntity>

    @Query("SELECT * FROM connectivity_scenarios WHERE deviceId = :deviceId ORDER BY capturedAt DESC")
    suspend fun listByDevice(deviceId: Long): List<ConnectivityScenarioEntity>
}

@Dao
interface VideoDao {
    @Insert
    suspend fun insert(analysis: VideoAnalysisEntity): Long

    @Query("SELECT * FROM video_analyses WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeBySession(sessionId: Long): Flow<List<VideoAnalysisEntity>>

    @Query("SELECT * FROM video_analyses WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    suspend fun listBySession(sessionId: Long): List<VideoAnalysisEntity>

    @Query("SELECT * FROM video_analyses WHERE deviceId = :deviceId ORDER BY timestamp DESC LIMIT 1")
    suspend fun latestByDevice(deviceId: Long): VideoAnalysisEntity?

    @Query("SELECT * FROM video_analyses WHERE deviceId = :deviceId ORDER BY timestamp DESC")
    suspend fun listByDevice(deviceId: Long): List<VideoAnalysisEntity>
}

@Dao
interface ComparisonDao {
    @Insert
    suspend fun insert(comparison: ComparisonEntity): Long

    @Query("SELECT * FROM comparisons WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeBySession(sessionId: Long): Flow<List<ComparisonEntity>>

    @Query("SELECT * FROM comparisons WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    suspend fun listBySession(sessionId: Long): List<ComparisonEntity>
}
