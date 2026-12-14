package com.fudoshin.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.fudoshin.app.data.db.AppInfoDao
import com.fudoshin.app.data.db.ColdTurkeyDao
import com.fudoshin.app.data.db.EmergencyExitDao
import com.fudoshin.app.data.db.RuleDao
import com.fudoshin.app.data.db.FudoshinDatabase
import com.fudoshin.app.data.db.UsageDao
import com.fudoshin.app.data.time.AndroidTimeSource
import com.fudoshin.app.domain.time.TrustedClock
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
    fun provideDatabase(@ApplicationContext context: Context): FudoshinDatabase =
        Room.databaseBuilder(context, FudoshinDatabase::class.java, FudoshinDatabase.NAME).build()

    @Provides fun provideAppInfoDao(db: FudoshinDatabase): AppInfoDao = db.appInfoDao()
    @Provides fun provideRuleDao(db: FudoshinDatabase): RuleDao = db.ruleDao()
    @Provides fun provideUsageDao(db: FudoshinDatabase): UsageDao = db.usageDao()
    @Provides fun provideColdTurkeyDao(db: FudoshinDatabase): ColdTurkeyDao = db.coldTurkeyDao()
    @Provides fun provideEmergencyExitDao(db: FudoshinDatabase): EmergencyExitDao = db.emergencyExitDao()

    @Provides
    @Singleton
    fun provideTrustedClock(source: AndroidTimeSource): TrustedClock = TrustedClock(source)
}
