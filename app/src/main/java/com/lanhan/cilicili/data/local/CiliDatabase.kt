package com.lanhan.cilicili.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SiteRuleEntity::class,
        SearchHistoryEntity::class,
        BookmarkEntity::class,
        SubscriptionTombstoneEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class CiliDatabase : RoomDatabase() {
    abstract fun siteRuleDao(): SiteRuleDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun subscriptionTombstoneDao(): SubscriptionTombstoneDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE site_rules ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'HTML'",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookmarks` (
                        `dedupKey` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `magnetUri` TEXT,
                        `infoHash` TEXT,
                        `sizeText` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `dateText` TEXT NOT NULL,
                        `seeders` INTEGER,
                        `peers` INTEGER,
                        `primarySiteId` INTEGER NOT NULL,
                        `primarySiteName` TEXT NOT NULL,
                        `detailUrl` TEXT,
                        `sourceNames` TEXT NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`dedupKey`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE site_rules ADD COLUMN probeKeyword TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "ALTER TABLE site_rules ADD COLUMN probeUrl TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE site_rules ADD COLUMN filesExpr TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "ALTER TABLE site_rules ADD COLUMN userModified INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subscription_tombstones` (
                        `id` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun build(context: Context): CiliDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CiliDatabase::class.java,
                "cilicili.db",
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()
    }
}
