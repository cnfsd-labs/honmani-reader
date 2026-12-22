/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstLookupOffsetTest {
    @Test
    fun skipsPunctuationInFrontOfTheFirstWord() {
        assertEquals(3, firstLookupOffset("「……待って！」"))
        assertEquals(0, firstLookupOffset("待って"))
        assertEquals(1, firstLookupOffset("待って", 1))
        // A character outside the basic plane is a letter too, and is not cut in half.
        assertEquals(1, firstLookupOffset("「𠮟る"))
    }

    @Test
    fun staysPutWithoutAnyWord() {
        assertEquals(0, firstLookupOffset("……！"))
        assertEquals(3, firstLookupOffset("待って……", 3))
        assertEquals(0, firstLookupOffset(""))
        assertEquals(2, firstLookupOffset("待つ", 9))
    }

    @Test
    fun theTitleDoesNotRepeatTheSentenceBelowIt() {
        assertFalse(titleAddsToSentence("待って！", "「待って！", nested = false))
        assertFalse(titleAddsToSentence("待って！", "待って！", nested = false))
        // Another word looked up from a definition, a chosen part of the sentence, or no sentence at all.
        assertTrue(titleAddsToSentence("待って！", "待って！", nested = true))
        assertTrue(titleAddsToSentence("待", "待って！", nested = false))
        assertTrue(titleAddsToSentence("待つ", "", nested = false))
    }
}
