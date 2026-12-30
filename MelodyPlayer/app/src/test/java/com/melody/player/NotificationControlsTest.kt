package com.melody.player

import com.melody.player.playback.favoriteButtonLabel
import com.melody.player.playback.notificationControlsState
import com.melody.player.playback.shuffleButtonLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationControlsTest {

    @Test
    fun favoriteHiddenWhenTrackIdMissingOrInvalid() {
        assertNull(notificationControlsState(false, null, setOf(1L)).favoriteTrackId)
        assertNull(notificationControlsState(false, 0L, setOf(1L)).favoriteTrackId)
        assertNull(notificationControlsState(false, -3L, setOf(1L)).favoriteTrackId)
    }

    @Test
    fun favoriteReflectsMembership() {
        val favorite = notificationControlsState(false, 7L, setOf(7L, 9L))
        assertEquals(7L, favorite.favoriteTrackId)
        assertTrue(favorite.isFavorite)

        val notFavorite = notificationControlsState(false, 8L, setOf(7L, 9L))
        assertEquals(8L, notFavorite.favoriteTrackId)
        assertFalse(notFavorite.isFavorite)
    }

    @Test
    fun shuffleFlagIsPreserved() {
        assertTrue(notificationControlsState(true, 7L, emptySet()).shuffle)
        assertFalse(notificationControlsState(false, 7L, emptySet()).shuffle)
    }

    @Test
    fun shuffleLabelFollowsState() {
        assertEquals("随机播放", shuffleButtonLabel(false))
        assertEquals("关闭随机播放", shuffleButtonLabel(true))
    }

    @Test
    fun favoriteLabelFollowsState() {
        assertEquals("收藏", favoriteButtonLabel(false))
        assertEquals("取消收藏", favoriteButtonLabel(true))
    }
}
