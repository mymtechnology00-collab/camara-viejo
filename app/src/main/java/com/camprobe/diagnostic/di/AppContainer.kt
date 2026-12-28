package com.camprobe.diagnostic.di

import android.content.Context
import androidx.room.Room
import com.camprobe.diagnostic.data.local.CamProbeDatabase
import com.camprobe.diagnostic.data.prefs.SettingsStore
import com.camprobe.diagnostic.data.repository.CamProbeRepository
import com.camprobe.diagnostic.scanner.BleScanner

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: CamProbeDatabase by lazy {
        Room.databaseBuilder(appContext, CamProbeDatabase::class.java, "camprobe.db")
            .addMigrations(CamProbeDatabase.MIGRATION_1_2)
            .build()
    }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val repository: CamProbeRepository by lazy { CamProbeRepository(appContext, database, settings) }
    val bleScanner: BleScanner by lazy { BleScanner(appContext) }
}
