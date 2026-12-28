package com.camprobe.diagnostic.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SessionEntity::class,
        DeviceEntity::class,
        BleObservationEntity::class,
        PortResultEntity::class,
        FindingEntity::class,
        GattRecordEntity::class,
        CloudSnapshotEntity::class,
        ObservationEntity::class,
        QrAnalysisEntity::class,
        WifiSnapshotEntity::class,
        NetworkServiceEntity::class,
        GattEventEntity::class,
        ConnectivityScenarioEntity::class,
        VideoAnalysisEntity::class,
        ComparisonEntity::class
    ],
    version = 2,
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
    abstract fun qrDao(): QrDao
    abstract fun wifiDao(): WifiDao
    abstract fun networkServiceDao(): NetworkServiceDao
    abstract fun gattEventDao(): GattEventDao
    abstract fun connectivityDao(): ConnectivityDao
    abstract fun videoDao(): VideoDao
    abstract fun comparisonDao(): ComparisonDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `qr_analyses` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `deviceId` INTEGER, " +
                        "`label` TEXT, `format` TEXT NOT NULL, `rawRedacted` TEXT NOT NULL, `fieldsJson` TEXT NOT NULL, " +
                        "`identifiersJson` TEXT NOT NULL, `model` TEXT, `manufacturer` TEXT, `confidence` TEXT NOT NULL, " +
                        "`sha256` TEXT NOT NULL, `rawLength` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_qr_analyses_sessionId` ON `qr_analyses` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_qr_analyses_deviceId` ON `qr_analyses` (`deviceId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `wifi_snapshots` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `deviceId` INTEGER, " +
                        "`capturedAt` INTEGER NOT NULL, `ssid` TEXT, `bssid` TEXT, `ipAddress` TEXT, `gateway` TEXT, `subnet` TEXT, " +
                        "`frequencyMhz` INTEGER, `rssi` INTEGER, `linkSpeedMbps` INTEGER, `internetAvailable` INTEGER NOT NULL, " +
                        "`wifiConnected` INTEGER NOT NULL, `networksJson` TEXT NOT NULL, `possibleCameraApsJson` TEXT NOT NULL, `note` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wifi_snapshots_sessionId` ON `wifi_snapshots` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wifi_snapshots_deviceId` ON `wifi_snapshots` (`deviceId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `network_services` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `deviceId` INTEGER, " +
                        "`timestamp` INTEGER NOT NULL, `source` TEXT NOT NULL, `protocol` TEXT NOT NULL, `name` TEXT, `host` TEXT, " +
                        "`port` INTEGER, `details` TEXT, `confidence` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_network_services_sessionId` ON `network_services` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_network_services_deviceId` ON `network_services` (`deviceId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `gatt_events` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `deviceId` INTEGER, " +
                        "`address` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `type` TEXT NOT NULL, `characteristicUuid` TEXT, " +
                        "`value` TEXT, `detail` TEXT)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gatt_events_sessionId` ON `gatt_events` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gatt_events_deviceId` ON `gatt_events` (`deviceId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gatt_events_address` ON `gatt_events` (`address`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `connectivity_scenarios` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `deviceId` INTEGER NOT NULL, " +
                        "`scenario` TEXT NOT NULL, `capturedAt` INTEGER NOT NULL, `cameraDetected` INTEGER NOT NULL, `cameraIp` TEXT, " +
                        "`phoneWifi` INTEGER NOT NULL, `internetAvailable` INTEGER NOT NULL, `servicesSummary` TEXT NOT NULL, " +
                        "`rtspResponded` INTEGER NOT NULL, `videoAvailability` TEXT NOT NULL, `internetDependency` TEXT NOT NULL, " +
                        "`errors` TEXT NOT NULL, `note` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_connectivity_scenarios_sessionId` ON `connectivity_scenarios` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_connectivity_scenarios_deviceId` ON `connectivity_scenarios` (`deviceId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `video_analyses` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `deviceId` INTEGER NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, `rtspStatus` TEXT NOT NULL, `rtspUrl` TEXT, `sdpVideoCodecs` TEXT NOT NULL, " +
                        "`sdpAudioCodecs` TEXT NOT NULL, `resolution` TEXT, `onvifMediaStatus` TEXT NOT NULL, `onvifStreamUri` TEXT, " +
                        "`hlsStatus` TEXT NOT NULL, `hlsUrl` TEXT, `hlsResolution` TEXT, `hlsCodecs` TEXT, `httpVideoStatus` TEXT NOT NULL, " +
                        "`webrtcStatus` TEXT NOT NULL, `p2pStatus` TEXT NOT NULL, `verdict` TEXT NOT NULL, `detail` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_video_analyses_sessionId` ON `video_analyses` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_video_analyses_deviceId` ON `video_analyses` (`deviceId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `comparisons` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `deviceAId` INTEGER NOT NULL, " +
                        "`deviceBId` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `score` INTEGER NOT NULL, `verdict` TEXT NOT NULL, " +
                        "`signalsJson` TEXT NOT NULL, `details` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_comparisons_sessionId` ON `comparisons` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_comparisons_deviceAId` ON `comparisons` (`deviceAId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_comparisons_deviceBId` ON `comparisons` (`deviceBId`)")
            }
        }
    }
}
