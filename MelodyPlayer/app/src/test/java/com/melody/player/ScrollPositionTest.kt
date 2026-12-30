package com.melody.player

import com.melody.player.data.ScrollPosition
import com.melody.player.data.decodeScrollPosition
import com.melody.player.data.encodeScrollPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrollPositionTest {

    @Test
    fun `编码后能原样解码`() {
        val encoded = encodeScrollPosition(12, 345)
        assertEquals("12:345", encoded)
        assertEquals(ScrollPosition(12, 345), decodeScrollPosition(encoded))
        assertEquals(ScrollPosition(0, 0), decodeScrollPosition(encodeScrollPosition(0, 0)))
    }

    @Test
    fun `负数写入时归零`() {
        assertEquals("0:0", encodeScrollPosition(-3, -9))
    }

    @Test
    fun `空值和损坏记录返回 null`() {
        assertNull(decodeScrollPosition(null))
        assertNull(decodeScrollPosition(""))
        assertNull(decodeScrollPosition("abc"))
        assertNull(decodeScrollPosition("12"))
        assertNull(decodeScrollPosition("12:abc"))
        assertNull(decodeScrollPosition("-1:20"))
        assertNull(decodeScrollPosition("12:-4"))
    }
}
