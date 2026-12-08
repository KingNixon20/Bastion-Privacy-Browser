package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BastionDao {

    // Bookmarks
    @Query("SELECT * FROM bookmarks ORDER BY isPinned DESC, createdAt DESC")
    fun observeBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE isPinned = 1 ORDER BY createdAt DESC LIMIT 8")
    fun observePinnedBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun getBookmarkByUrl(url: String): BookmarkEntity?

    @Query("SELECT * FROM bookmarks WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' LIMIT 5")
    suspend fun searchBookmarks(query: String): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Update
    suspend fun updateBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteBookmarkByUrl(url: String)

    @Query("DELETE FROM bookmarks")
    suspend fun clearAllBookmarks()

    // History
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 250")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY visitedAt DESC LIMIT 6")
    suspend fun searchHistory(query: String): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: HistoryEntity): Long

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearAllHistory()

    // Filter Rules
    @Query("SELECT * FROM filter_rules ORDER BY isBuiltIn ASC, id DESC")
    fun observeFilterRules(): Flow<List<FilterRuleEntity>>

    @Query("SELECT COUNT(*) FROM filter_rules")
    suspend fun countFilterRules(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFilterRule(rule: FilterRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFilterRules(rules: List<FilterRuleEntity>)

    @Query("UPDATE filter_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setFilterRuleEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE filter_rules SET isEnabled = :enabled WHERE category = :category")
    suspend fun setFilterRulesEnabledByCategory(category: String, enabled: Boolean)

    @Query("DELETE FROM filter_rules WHERE id = :id")
    suspend fun deleteFilterRuleById(id: Long)

    // Per-site shields
    @Query("SELECT * FROM site_shields")
    fun observeAllSiteShields(): Flow<List<SiteShieldEntity>>

    @Query("SELECT * FROM site_shields WHERE host = :host LIMIT 1")
    suspend fun getSiteShield(host: String): SiteShieldEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSiteShield(shield: SiteShieldEntity)

    @Query("DELETE FROM site_shields")
    suspend fun clearSiteShields()
}
