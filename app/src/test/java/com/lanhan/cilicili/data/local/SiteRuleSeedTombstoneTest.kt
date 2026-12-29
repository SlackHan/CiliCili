package com.lanhan.cilicili.data.local

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.test.runTest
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
class SiteRuleSeedTombstoneTest {

    @Test
    fun `deleted built-in public source is not resurrected by seedMissingPublicSources`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, CiliDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = SiteRuleRepository(
            context = context,
            dao = db.siteRuleDao(),
            tombstoneDao = db.subscriptionTombstoneDao(),
            database = db,
        )
        repository.ensureSeeded()
        repository.deleteRule(10101L)
        repository.seedMissingPublicSources()
        assertTrue(db.siteRuleDao().getAll().none { it.id == 10101L })
        assertTrue(db.subscriptionTombstoneDao().getAllIds().contains(10101L))
        db.close()
    }
}
