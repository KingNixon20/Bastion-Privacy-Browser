package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

enum class FilterRuleType {
    BLOCK_DOMAIN,
    BLOCK_SUBSTRING,
    ALLOW_DOMAIN,
    COSMETIC_CSS
}

@Entity(tableName = "filter_rules")
data class FilterRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val ruleType: FilterRuleType,
    val category: String,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false
)

@Entity(tableName = "site_shields")
data class SiteShieldEntity(
    @PrimaryKey val host: String,
    val shieldsEnabled: Boolean = true,
    val blockAdsTrackers: Boolean = true,
    val blockScripts: Boolean = false,
    val blockThirdPartyCookies: Boolean = true,
    val antiFingerprinting: Boolean = true,
    val useCustomServer: Boolean? = null
)
