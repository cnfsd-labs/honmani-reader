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
}
