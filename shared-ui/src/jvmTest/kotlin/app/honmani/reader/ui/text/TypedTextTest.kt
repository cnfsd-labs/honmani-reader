/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.ui.text

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypedTextTest {
    private fun TypedText.key(letter: Char) {
        val at = field.selection.start
        val text = field.text.substring(0, at) + letter + field.text.substring(at)
        assertEquals(text, type(TextFieldValue(text, TextRange(at + 1))))
    }

    @Test
    fun lettersTypedFasterThanTheAnswerKeepTheirPlace() {
        val typed = TypedText("")
        typed.arrived("")
        typed.key('t')
        typed.key('e')
        typed.arrived("t")
        typed.key('b')
        // "te" was skipped: only the newest value need arrive.
        typed.arrived("teb")
        typed.key('u')
        assertEquals("tebu", typed.field.text)
        assertEquals(TextRange(4), typed.field.selection)
    }

    @Test
    fun aTextFromOutsideReplacesTheTypedOne() {
        val typed = TypedText("")
        typed.key('a')
        typed.arrived("a")
        typed.arrived("")
        assertEquals("", typed.field.text)
        typed.arrived("猫")
        assertEquals("猫", typed.field.text)
        assertEquals(TextRange(1), typed.field.selection)
    }

    @Test
    fun movingTheCursorIsNoNewText() {
        val typed = TypedText("猫")
        assertNull(typed.type(TextFieldValue("猫", TextRange(0))))
        assertEquals(TextRange(0), typed.field.selection)
    }
}
