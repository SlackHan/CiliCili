package com.lanhan.cilicili.data.local

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DatabaseGuardTest {

    @Test
    fun `room schema export is enabled and current snapshot exists`() {
        val dbSource = readRepoFile("app/src/main/java/com/lanhan/cilicili/data/local/CiliDatabase.kt")
        assertTrue("CiliDatabase must export Room schemas", dbSource.contains("exportSchema = true"))
        val version = currentDbVersion(dbSource)
        val schema = resolveRepoFile("app/schemas/com.lanhan.cilicili.data.local.CiliDatabase/$version.json")
        assertTrue("Missing Room schema snapshot for version $version", schema.isFile)
        val ksp = readRepoFile("app/build.gradle.kts")
        assertTrue(ksp.contains("room.schemaLocation"))
    }

    @Test
    fun `database version bump requires registered migration and sqlite migration test`() {
        val dbSource = readRepoFile("app/src/main/java/com/lanhan/cilicili/data/local/CiliDatabase.kt")
        val version = currentDbVersion(dbSource)
        assertTrue("Database version must be >= 2 to require a migration", version >= 2)
        val migrationName = "MIGRATION_${version - 1}_$version"
        assertTrue(
            "Missing $migrationName for @Database(version = $version)",
            Regex("""val\s+$migrationName\s*=""").containsMatchIn(dbSource),
        )
        val registered = Regex("""addMigrations\(([^)]*)\)""").find(dbSource)?.groupValues?.get(1).orEmpty()
        assertTrue("$migrationName must be registered in addMigrations", registered.contains(migrationName))

        val testRoot = resolveRepoFile("app/src/test")
        val coveringTests = testRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val text = file.readText()
                text.contains(migrationName) &&
                    (text.contains("sqlite.version = ${version - 1}") || text.contains("version = ${version - 1}")) &&
                    (text.contains("Room.databaseBuilder") || text.contains("Migration"))
            }
            .toList()
        assertTrue(
            "No real SQLite migration test covers upgrade to version $version ($migrationName)",
            coveringTests.isNotEmpty(),
        )
    }

    @Test
    fun `multi-write repository methods stay inside a transaction`() {
        val repoFiles = listOf(
            "app/src/main/java/com/lanhan/cilicili/data/local/SiteRuleRepository.kt",
            "app/src/main/java/com/lanhan/cilicili/data/local/BookmarkRepository.kt",
        )
        val daoSources = listOf(
            readRepoFile("app/src/main/java/com/lanhan/cilicili/data/local/SiteRuleEntity.kt"),
            readRepoFile("app/src/main/java/com/lanhan/cilicili/data/local/BookmarkEntity.kt"),
        ).joinToString("\n")
        val writeCall = Regex("""\b(?:dao|tombstoneDao)\??\.(upsertAll|upsert|deleteById|deleteByIds|deleteAll|deleteNonApiRules|disableByIds|insert|clearAll|updateResolvedMagnet)\(""")
        val violations = mutableListOf<String>()
        repoFiles.forEach { relative ->
            val source = readRepoFile(relative)
            extractFunctions(source).forEach { (name, body) ->
                val writes = writeCall.findAll(body).map { it.groupValues[1] }.toList()
                if (writes.size < 2) return@forEach
                val transactional = body.contains("inTransaction") ||
                    body.contains("withTransaction") ||
                    writes.all { daoMethodIsTransactional(daoSources, it) }
                if (!transactional) {
                    violations += "$relative#$name writes=$writes"
                }
            }
        }
        assertTrue(
            "Multi-write repository methods must use inTransaction/withTransaction or DAO @Transaction:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    private fun daoMethodIsTransactional(daoSources: String, method: String): Boolean {
        val pattern = Regex("""((?:@\w+(?:\([^)]*\))?\s*)+)suspend fun $method\(""")
        val match = pattern.find(daoSources) ?: return false
        return match.groupValues[1].contains("@Transaction")
    }

    private fun extractFunctions(source: String): List<Pair<String, String>> {
        val header = Regex("""(?:override\s+)?(?:suspend\s+)?fun\s+(\w+)\s*\(""")
        val matches = header.findAll(source).toList()
        return matches.mapIndexed { index, match ->
            val start = match.range.first
            val end = matches.getOrNull(index + 1)?.range?.first ?: source.length
            match.groupValues[1] to source.substring(start, end)
        }
    }

    private fun currentDbVersion(dbSource: String): Int {
        val match = Regex("""version\s*=\s*(\d+)""").find(dbSource)
            ?: error("Could not read @Database version")
        return match.groupValues[1].toInt()
    }

    private fun readRepoFile(relative: String): String = resolveRepoFile(relative).readText()

    private fun resolveRepoFile(relative: String): File {
        val candidates = listOf(File(relative), File("../$relative"), File("../../$relative"))
        return candidates.firstOrNull { it.exists() } ?: error("Could not locate $relative")
    }
}
