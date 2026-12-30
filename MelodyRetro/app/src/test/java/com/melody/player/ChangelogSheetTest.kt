package com.melody.player

import com.melody.player.ui.components.changelogEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogSheetTest {

    @Test
    fun entriesAreOrderedNewestFirst() {
        assertEquals("2.15.1", changelogEntries.first().version)
        val versions = changelogEntries.map { entry ->
            entry.version.substringBefore(" / ").split(".").map { it.toInt() }
        }
        versions.zipWithNext().forEach { (newer, older) ->
            assertTrue("changelog must be newest first", compareVersions(newer, older) > 0)
        }
    }

    @Test
    fun everyEntryHasChineseAndEnglishItems() {
        changelogEntries.forEach { entry ->
            assertTrue("missing zh items for ${entry.version}", entry.itemsZh.isNotEmpty())
            assertTrue("missing en items for ${entry.version}", entry.itemsEn.isNotEmpty())
            assertEquals(
                "zh/en item count mismatch for ${entry.version}",
                entry.itemsZh.size,
                entry.itemsEn.size,
            )
            entry.itemsZh.forEach { assertTrue(it.isNotBlank()) }
            entry.itemsEn.forEach { assertTrue(it.isNotBlank()) }
        }
    }

    @Test
    fun latestEntryMentionsNotificationControls() {
        val latest = changelogEntries.first()
        assertTrue(latest.itemsZh.any { "通知栏" in it })
        assertTrue(latest.itemsEn.any { "notification" in it.lowercase() })
    }

    private fun compareVersions(a: List<Int>, b: List<Int>): Int {
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val diff = (a.getOrNull(i) ?: 0) - (b.getOrNull(i) ?: 0)
            if (diff != 0) return diff
        }
        return 0
    }
}
