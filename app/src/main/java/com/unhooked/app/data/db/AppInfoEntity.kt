package com.unhooked.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** An installed app the user can pick (spec §8). */
@Entity(tableName = "app_info")
data class AppInfoEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val lastSeen: Long,
)
