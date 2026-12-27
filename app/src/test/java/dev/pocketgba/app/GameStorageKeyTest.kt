package dev.pocketgba.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GameStorageKeyTest {
    @Test
    fun sameUriProducesSameKey() {
        assertEquals(
            GameStorageKey.fromUri("content://provider/document/rom.gba"),
            GameStorageKey.fromUri("content://provider/document/rom.gba")
        )
    }

    @Test
    fun differentUrisProduceDifferentKeys() {
        assertNotEquals(
            GameStorageKey.fromUri("content://provider/document/first.gba"),
            GameStorageKey.fromUri("content://provider/document/second.gba")
        )
    }

    @Test
    fun keyIsLowercaseSha256Hex() {
        val key = GameStorageKey.fromUri("content://provider/document/rom.gba")
        assertEquals(64, key.length)
        assertEquals(key.lowercase(), key)
        assertEquals(true, key.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
