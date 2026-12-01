package app.honmani.reader.ui.dictionaries

import app.honmani.reader.R
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogDescriptionTest {
    @Test
    fun jmdictSaysItIsAnAlternativeWhileJitendexIsInstalled() {
        assertEquals(R.string.catalog_jmdict_english, catalogDescription("jmdict-english", emptySet()))
        assertEquals(R.string.catalog_jmdict_english_instead, catalogDescription("jmdict-english", setOf("jitendex")))
    }

    @Test
    fun jitendexSaysItIsAnAlternativeWhileJmdictIsInstalled() {
        assertEquals(R.string.catalog_jitendex, catalogDescription("jitendex", emptySet()))
        assertEquals(R.string.catalog_jitendex_instead, catalogDescription("jitendex", setOf("jmdict-english")))
    }

    @Test
    fun otherDictionariesKeepTheirLine() {
        assertEquals(R.string.catalog_kanjidic, catalogDescription("kanjidic-english", setOf("jitendex")))
    }
}
