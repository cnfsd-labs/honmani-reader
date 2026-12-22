/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.resources

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class SharedStringsTest {
    /** Compose's resources only fill in `%1$d`; Android's `%%` would be shown as two signs. */
    @Test
    fun noDoubledPercentSigns() {
        val strings = File("src/commonMain/composeResources/values/strings.xml").readLines()
        assertEquals(emptyList<String>(), strings.filter { "%%" in it })
    }

    /** Android's escapes for quotes would be shown with their backslash. */
    @Test
    fun noEscapedQuotes() {
        val strings = File("src/commonMain/composeResources/values/strings.xml").readLines()
        assertEquals(emptyList<String>(), strings.filter { "\\\"" in it || "\\'" in it })
    }
}
