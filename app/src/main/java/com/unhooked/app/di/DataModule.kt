package com.unhooked.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.unhooked.app.data.db.AppInfoDao
import com.unhooked.app.data.db.ColdTurkeyDao
import com.unhooked.app.data.db.EmergencyExitDao
import com.unhooked.app.data.db.RuleDao
import com.unhooked.app.data.db.UnhookedDatabase
import com.unhooked.app.data.db.UsageDao
import com.unhooked.app.data.time.AndroidTimeSource
import com.unhooked.app.domain.time.TrustedClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): UnhookedDatabase =
        Room.databaseBuilder(context, UnhookedDatabase::class.java, UnhookedDatabase.NAME).build()

    @Provides fun provideAppInfoDao(db: UnhookedDatabase): AppInfoDao = db.appInfoDao()
    @Provides fun provideRuleDao(db: UnhookedDatabase): RuleDao = db.ruleDao()
    @Provides fun provideUsageDao(db: UnhookedDatabase): UsageDao = db.usageDao()
    @Provides fun provideColdTurkeyDao(db: UnhookedDatabase): ColdTurkeyDao = db.coldTurkeyDao()
    @Provides fun provideEmergencyExitDao(db: UnhookedDatabase): EmergencyExitDao = db.emergencyExitDao()

    @Provides
    @Singleton
    fun provideTrustedClock(source: AndroidTimeSource): TrustedClock = TrustedClock(source)
}
