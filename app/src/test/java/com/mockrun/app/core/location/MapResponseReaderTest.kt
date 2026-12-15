package com.mockrun.app.core.location

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class MapResponseReaderTest {
    @Test fun exactByteLimitKeepsUtf8IntactIncludingSupplementaryCharacters() {
        val text = """{"地名":"沿河🌊"}"""
        val body = text.toByteArray(Charsets.UTF_8)
        assertTrue(body.size > text.length)
        assertEquals(text, body.inputStream().use { it.readMapResponse(body.size) })
        assertThrows(MapResponseTooLarge::class.java) {
            body.inputStream().use { it.readMapResponse(body.size - 1) }
        }
    }

    @Test fun stopsAfterOneExtraByteEvenWithoutAKnownLength() {
        val source = ByteArrayInputStream(ByteArray(40_000))
        val total = source.available()
        val budget = 16_384
        assertThrows(MapResponseTooLarge::class.java) { source.use { it.readMapResponse(budget) } }
        assertEquals(budget + 1, total - source.available())
    }

    @Test fun readsSmallAndEmptyBodiesWithoutMistakingEofForOversize() {
        assertEquals("", ByteArray(0).inputStream().use { it.readMapResponse(4) })
        assertEquals("{}", "{}".byteInputStream().use { it.readMapResponse(4) })
    }
}
