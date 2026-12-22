/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * What a text field shows while its text also lives in a view model, whose copy may come back a few keys late.
 * Showing that copy directly loses or misplaces letters typed quickly: the field keeps its own text and takes
 * over only what it did not send itself (cleared, or chosen from a history).
 */
class TypedText(initial: String) {
    var field by mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
        private set
    private val sent = ArrayDeque<String>()

    /** The reader typed; returns the text to pass on, null if only the cursor moved. */
    fun type(value: TextFieldValue): String? {
        val textChanged = value.text != field.text
        field = value
        if (!textChanged) return null
        sent.addLast(value.text)
        return value.text
    }

    /** The view model's copy is now [text]. */
    fun arrived(text: String) {
        val echo = sent.indexOf(text)
        if (echo >= 0) {
            repeat(echo + 1) { sent.removeFirst() }
        } else if (text != field.text) {
            sent.clear()
            field = TextFieldValue(text, TextRange(text.length))
        }
    }
}

@Composable
fun rememberTypedText(text: String): TypedText {
    val typed = remember { TypedText(text) }
    LaunchedEffect(text) { typed.arrived(text) }
    return typed
}
