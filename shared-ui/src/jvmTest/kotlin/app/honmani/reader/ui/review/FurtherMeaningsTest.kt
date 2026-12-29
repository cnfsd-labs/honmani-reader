package app.honmani.reader.ui.review

import app.honmani.reader.lookup.Sense
import org.junit.Assert.assertEquals
import org.junit.Test

class FurtherMeaningsTest {
    private val senses = listOf(
        Sense(listOf("readiness", "preparedness")), Sense(listOf("resolution")), Sense(listOf("resignation")), Sense(listOf("enlightenment")),
    )

    @Test
    fun theNextTwoMeaningsFollowTheFirst() {
        assertEquals(listOf("resolution", "resignation"), furtherMeanings("readiness; preparedness", senses))
    }

    @Test
    fun aMeaningOfTheReadersOwnOrADecksStandsAlone() {
        assertEquals(emptyList<String>(), furtherMeanings("being ready for it", senses))
        assertEquals(emptyList<String>(), furtherMeanings("", senses))
        assertEquals(emptyList<String>(), furtherMeanings("readiness", emptyList()))
    }

    @Test
    fun besideADecksMeaningTheDictionarysFirstOnesStand() {
        assertEquals(listOf("readiness; preparedness", "resolution"), furtherMeanings("being ready for it", senses, beside = true))
        assertEquals(listOf("readiness; preparedness", "resignation"), furtherMeanings("Resolution", senses, beside = true))
    }
}
