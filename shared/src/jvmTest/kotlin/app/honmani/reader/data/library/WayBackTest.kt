package app.honmani.reader.data.library

import app.honmani.reader.data.ai.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WayBackTest {
    private val store = InMemoryKeyValueStore()
    private val wayBack = WayBack(store)

    @Test
    fun offersThePlaceBeforeTheJump_alsoAfterTheBookWasClosed() {
        wayBack.jumped(ttuId = 7, from = 75_000, to = 1_000, total = 150_000)
        assertEquals(75_000L, wayBack.from(7, 1_000)?.characters)
        assertEquals(75_000L, WayBack(store).from(7, 1_200)?.characters)
        assertNull(wayBack.from(8, 1_000))
    }

    @Test
    fun lookingInSeveralPlacesKeepsTheWayBackToWhereTheReaderWasReading() {
        wayBack.jumped(7, 75_000, 1_000, 150_000)
        wayBack.jumped(7, 1_300, 140_000, 150_000)
        assertEquals(75_000L, wayBack.from(7, 140_000)?.characters)
    }

    @Test
    fun readingOnAtTheNewPlaceEndsIt_andTheNextJumpStartsThere() {
        wayBack.jumped(7, 75_000, 1_000, 150_000)
        assertNull(wayBack.from(7, 1_000 + WayBack.READ_ON))
        wayBack.jumped(7, 9_000, 100_000, 150_000)
        assertEquals(9_000L, wayBack.from(7, 100_000)?.characters)
    }

    @Test
    fun aShortStoryHasAWayBackToo() {
        wayBack.jumped(7, 285, 700, 934)
        assertEquals(285L, wayBack.from(7, 700)?.characters)
        assertNull(wayBack.from(7, 300))
    }

    @Test
    fun nothingToOfferWhereTheReaderWasAlready() {
        wayBack.jumped(7, 75_000, 75_100, 150_000)
        assertNull(wayBack.place.value)
        wayBack.jumped(7, 75_000, 1_000, 150_000)
        // Back by hand, with a bookmark say.
        assertNull(wayBack.from(7, 75_200))
        wayBack.jumped(7, 1_000, 75_000, 150_000)
        assertNull(wayBack.place.value)
        wayBack.jumped(7, 75_000, 1_000, 150_000)
        wayBack.clear()
        assertNull(WayBack(store).from(7, 1_000))
    }
}
