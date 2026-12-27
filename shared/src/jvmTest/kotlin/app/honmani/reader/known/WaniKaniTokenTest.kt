package app.honmani.reader.known

import app.honmani.reader.data.ai.FakeCipher
import app.honmani.reader.data.ai.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaniKaniTokenTest {
    @Test
    fun remembersTheTokenEncrypted_untilToldToForget() {
        val store = InMemoryKeyValueStore()
        val token = WaniKaniToken(store, FakeCipher())
        assertNull(token.remembered())

        assertTrue(token.remember(" abc-123 "))

        assertEquals("abc-123", WaniKaniToken(store, FakeCipher()).remembered())
        assertTrue("abc-123" != store.getString("wanikani_token", null))
        token.forget()
        assertNull(token.remembered())
    }
}
