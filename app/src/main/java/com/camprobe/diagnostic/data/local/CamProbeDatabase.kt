package com.camprobe.diagnostic.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SessionEntity::class,
        DeviceEntity::class,
        BleObservationEntity::class,
        PortResultEntity::class,
        FindingEntity::class,
        GattRecordEntity::class,
        CloudSnapshotEntity::class,
        ObservationEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class CamProbeDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun deviceDao(): DeviceDao
    abstract fun bleDao(): BleDao
    abstract fun portDao(): PortDao
    abstract fun findingDao(): FindingDao
    abstract fun gattDao(): GattDao
    abstract fun cloudDao(): CloudDao
    abstract fun observationDao(): ObservationDao
    abstract fun maintenanceDao(): MaintenanceDao
}
