package com.lanhan.cilicili.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
@Config(sdk = [35], application = Application::class)
class CiliDatabaseMigration45Test {

    @Test
    fun `migration 4 to 5 preserves existing rows and adds new columns`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val dbName = "migrate-4-5.db"
        context.deleteDatabase(dbName)
        context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null).use { sqlite ->
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `site_rules` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `info` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `time` TEXT NOT NULL, `updateTime` TEXT NOT NULL, `method` TEXT NOT NULL, `mainUrl` TEXT NOT NULL, `searchUrl` TEXT NOT NULL, `headersJson` TEXT NOT NULL, `groupExpr` TEXT NOT NULL, `titleExpr` TEXT NOT NULL, `dateExpr` TEXT NOT NULL, `sizeExpr` TEXT NOT NULL, `urlExpr` TEXT NOT NULL, `magnetExpr` TEXT NOT NULL, `healthStatus` TEXT NOT NULL, `lastLatencyMs` INTEGER, `lastCheckedAt` INTEGER, `lastErrorMessage` TEXT, `sourceType` TEXT NOT NULL, `probeKeyword` TEXT NOT NULL, `probeUrl` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `search_history` (`keyword` TEXT NOT NULL, `searchedAt` INTEGER NOT NULL, PRIMARY KEY(`keyword`))",
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `bookmarks` (`dedupKey` TEXT NOT NULL, `title` TEXT NOT NULL, `magnetUri` TEXT, `infoHash` TEXT, `sizeText` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `dateText` TEXT NOT NULL, `seeders` INTEGER, `peers` INTEGER, `primarySiteId` INTEGER NOT NULL, `primarySiteName` TEXT NOT NULL, `detailUrl` TEXT, `sourceNames` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`dedupKey`))",
            )
            sqlite.execSQL(
                """
                INSERT INTO site_rules (
                    id, name, info, enabled, sortOrder, time, updateTime, method, mainUrl, searchUrl,
                    headersJson, groupExpr, titleExpr, dateExpr, sizeExpr, urlExpr, magnetExpr,
                    healthStatus, lastLatencyMs, lastCheckedAt, lastErrorMessage, sourceType, probeKeyword, probeUrl
                ) VALUES (
                    10101, 'PublicApi', '', 1, 0, '', '', 'GET', 'https://example.org', 'https://example.org/s',
                    '{}', '$', 'title', '', '', '', '',
                    'OK', 12, 1, NULL, 'JSON_API', '', ''
                )
                """.trimIndent(),
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)",
            )
            sqlite.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES(42, '340a104b06df35750103af249aae0e89')",
            )
            sqlite.version = 4
        }

        val room = Room.databaseBuilder(context, CiliDatabase::class.java, dbName)
            .addMigrations(CiliDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
        val rules = room.siteRuleDao().getAll()
        assertEquals(1, rules.size)
        assertEquals("PublicApi", rules.first().name)
        assertEquals("", rules.first().filesExpr)
        assertEquals(false, rules.first().userModified)
        room.subscriptionTombstoneDao().insert(SubscriptionTombstoneEntity(10101))
        assertTrue(room.subscriptionTombstoneDao().getAllIds().contains(10101L))
        room.close()
        context.deleteDatabase(dbName)
    }
}
