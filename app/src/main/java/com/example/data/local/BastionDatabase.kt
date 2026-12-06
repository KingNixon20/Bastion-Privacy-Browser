package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class BastionTypeConverters {
    @TypeConverter
    fun fromFilterRuleType(type: FilterRuleType): String = type.name

    @TypeConverter
    fun toFilterRuleType(value: String): FilterRuleType =
        runCatching { FilterRuleType.valueOf(value) }.getOrDefault(FilterRuleType.BLOCK_DOMAIN)
}

@Database(
    entities = [
        BookmarkEntity::class,
        HistoryEntity::class,
        FilterRuleEntity::class,
        SiteShieldEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(BastionTypeConverters::class)
abstract class BastionDatabase : RoomDatabase() {
    abstract fun bastionDao(): BastionDao

    companion object {
        @Volatile
        private var instance: BastionDatabase? = null

        fun getInstance(context: Context): BastionDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BastionDatabase::class.java,
                    "bastion_local_vault.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
