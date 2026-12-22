package app.honmani.reader.ui.dictionaries

import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.catalog_jitendex
import app.honmani.reader.sharedui.resources.catalog_jitendex_instead
import app.honmani.reader.sharedui.resources.catalog_jmdict_english
import app.honmani.reader.sharedui.resources.catalog_jmdict_english_instead
import app.honmani.reader.sharedui.resources.catalog_kanjidic
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogDescriptionTest {
    @Test
    fun jmdictSaysItIsAnAlternativeWhileJitendexIsInstalled() {
        assertEquals(Res.string.catalog_jmdict_english, catalogDescription("jmdict-english", emptySet()))
        assertEquals(Res.string.catalog_jmdict_english_instead, catalogDescription("jmdict-english", setOf("jitendex")))
    }

    @Test
    fun jitendexSaysItIsAnAlternativeWhileJmdictIsInstalled() {
        assertEquals(Res.string.catalog_jitendex, catalogDescription("jitendex", emptySet()))
        assertEquals(Res.string.catalog_jitendex_instead, catalogDescription("jitendex", setOf("jmdict-english")))
    }

    @Test
    fun otherDictionariesKeepTheirLine() {
        assertEquals(Res.string.catalog_kanjidic, catalogDescription("kanjidic-english", setOf("jitendex")))
    }
}
