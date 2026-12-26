package app.honmani.reader.data.dictionary

import java.time.LocalDate

/** A dictionary Honmani offers to download, from the URL the dictionary itself publishes. */
data class CatalogDictionary(
    val id: String,
    val name: String,
    /** Installed dictionaries whose title starts with this are this one (titles carry dates). */
    val titlePrefix: String,
    /** The `downloadUrl` from the dictionary's own index.json; it always points to the latest. */
    val url: String,
    /**
     * A pinned, known-good release on the same host, downloaded when the latest release at [url]
     * turns out incomplete (the publisher sometimes ships one without its banks); null if none.
     */
    val fallbackUrl: String? = null,
    /** Approximate download size, for display. */
    val sizeMb: Int,
    val license: String,
    val recommended: Boolean = false,
    val kind: Kind = Kind.TERMS,
    val format: DictionaryFileFormat = DictionaryFileFormat.YOMITAN,
) {
    /** What the dictionary adds to a lookup, for grouping in the list. */
    enum class Kind {
        TERMS,

        /** Definitions in Japanese (国語), for advanced learners. */
        JAPANESE,
        KANJI,
        FREQUENCY,
        PITCH,

        /** Names of people, places and companies (JMnedict): looked up after ordinary words. */
        NAMES,
    }
}

/**
 * Dictionaries offered for one-tap download. The URLs are GitHub "latest release" links, which
 * stay the same across releases. If one breaks, the download fails with a message; importing a
 * file still works. yomidevs' builds are sometimes incomplete: those entries fall back to the
 * release of [YOMIDEVS_FALLBACK_TAG].
 */
object DictionaryCatalog {
    /** Title prefix of JMnedict, whose entries rank below ordinary words of the same match. */
    const val NAMES_TITLE = "JMnedict"

    /** The last yomidevs/jmdict-yomitan release known to be complete. */
    private const val YOMIDEVS_FALLBACK_TAG = "2026-11-11"

    private fun yomidevsFallback(file: String) =
        "https://github.com/yomidevs/jmdict-yomitan/releases/download/$YOMIDEVS_FALLBACK_TAG/$file"

    /** Whether a dictionary of this title holds names (JMnedict). */
    fun isNames(title: String): Boolean =
        title.startsWith(NAMES_TITLE) && title.getOrNull(NAMES_TITLE.length)?.isLetter() != true

    val dictionaries = listOf(
        CatalogDictionary(
            id = "jitendex",
            name = "Jitendex",
            titlePrefix = "Jitendex",
            url = "https://github.com/stephenmk/stephenmk.github.io/releases/latest/download/jitendex-yomitan.zip",
            sizeMb = 39,
            // Its index.json: CC BY-SA 4.0 by Stephen Kraus, with JMdict (EDRDG) and Tatoeba sentences inside.
            license = "CC BY-SA 4.0 (jitendex.org, Stephen Kraus; includes JMdict and Tatoeba)",
            recommended = true,
        ),
        CatalogDictionary(
            id = "jmdict-english",
            name = "JMdict (English)",
            titlePrefix = "JMdict",
            url = "https://github.com/yomidevs/jmdict-yomitan/releases/latest/download/JMdict_english.zip",
            fallbackUrl = yomidevsFallback("JMdict_english.zip"),
            sizeMb = 16,
            license = "CC BY-SA 4.0 (EDRDG)",
        ),
        CatalogDictionary(
            id = "jmnedict",
            name = "JMnedict (names)",
            titlePrefix = NAMES_TITLE,
            // Same publisher and release as JMdict; its index.json title is "JMnedict [date]".
            url = "https://github.com/yomidevs/jmdict-yomitan/releases/latest/download/JMnedict.zip",
            fallbackUrl = yomidevsFallback("JMnedict.zip"),
            sizeMb = 11,
            license = "CC BY-SA 4.0 (EDRDG)",
            kind = CatalogDictionary.Kind.NAMES,
        ),
        CatalogDictionary(
            id = "wiktionary-japanese",
            name = "Wiktionary (Japanese)",
            titlePrefix = "wty-ja-ja",
            // Japanese Wiktionary converted by wty (yomidevs); the downloadUrl of its index.json.
            url = "https://huggingface.co/datasets/daxida/wty-release/resolve/main/latest/dict/ja/ja/wty-ja-ja.zip",
            sizeMb = 14,
            license = "CC BY-SA 4.0 (Wiktionary)",
            kind = CatalogDictionary.Kind.JAPANESE,
        ),
        CatalogDictionary(
            id = "kanjidic-english",
            name = "KANJIDIC (English)",
            titlePrefix = "KANJIDIC",
            url = "https://github.com/yomidevs/jmdict-yomitan/releases/latest/download/KANJIDIC_english.zip",
            fallbackUrl = yomidevsFallback("KANJIDIC_english.zip"),
            sizeMb = 1,
            license = "CC BY-SA 4.0 (EDRDG)",
            recommended = true,
            kind = CatalogDictionary.Kind.KANJI,
        ),
        CatalogDictionary(
            id = "jiten-frequency",
            name = "Jiten frequency",
            titlePrefix = "Jiten",
            // Jiten's own download link (also Yomitan's recommended one); always the latest list.
            url = "https://api.jiten.moe/api/frequency-list/download?downloadType=yomitan",
            sizeMb = 8,
            license = "CC BY-SA 4.0 (jiten.moe)",
            recommended = true,
            kind = CatalogDictionary.Kind.FREQUENCY,
        ),
        CatalogDictionary(
            id = "kanjium-pitch",
            name = "Kanjium pitch accents",
            titlePrefix = KanjiumAccents.TITLE,
            // The source list itself; Honmani converts it on import (see KanjiumAccents).
            url = "https://raw.githubusercontent.com/mifunetoshiro/kanjium/master/data/source_files/raw/accents.txt",
            sizeMb = 3,
            license = "CC BY-SA 4.0 (Kanjium, Uros O.)",
            recommended = true,
            kind = CatalogDictionary.Kind.PITCH,
            format = DictionaryFileFormat.KANJIUM_ACCENTS,
        ),
    )

    /**
     * What the first-start screen downloads with one tap, in this order (the first one's
     * definitions show first): definitions in English, or in Japanese with English after them,
     * then kanji, word frequency and pitch accent.
     */
    fun starterPack(japanese: Boolean): List<CatalogDictionary> {
        val ids = if (japanese) {
            listOf("wiktionary-japanese", "jitendex", "kanjidic-english", "jiten-frequency", "kanjium-pitch")
        } else {
            listOf("jitendex", "kanjidic-english", "jiten-frequency", "kanjium-pitch")
        }
        return ids.map { id -> dictionaries.first { it.id == id } }
    }

    /** The frequency list the one-tap offers download when a feature needs one (the starter pack's). */
    val frequency: CatalogDictionary get() = dictionaries.first { it.id == "jiten-frequency" }

    /** The word dictionary the one-tap offers download when a feature needs one (the starter pack's English one). */
    val words: CatalogDictionary get() = dictionaries.first { it.id == "jitendex" }

    /** "Jitendex.org [date]" is Jitendex, but not Jiten: the prefix must end at a non-letter. */
    fun isInstalled(dictionary: CatalogDictionary, installedTitles: Collection<String>): Boolean =
        installedTitles.any { isTitleOf(dictionary, it) }

    private fun isTitleOf(dictionary: CatalogDictionary, title: String): Boolean =
        title.startsWith(dictionary.titlePrefix) && title.getOrNull(dictionary.titlePrefix.length)?.isLetter() != true

    /** What an installed dictionary is called in the list: "Wiktionary (Japanese)" rather than its own "wty-ja-ja". */
    fun nameOf(title: String): String = dictionaries.firstOrNull { isTitleOf(it, title) }?.name ?: title

    /**
     * The day a revision is from, if it says one: "2026.11.23.0", "Jiten 26-11-27" and "kanjidic2.2026-334"
     * (the day of the year) do, "kanjium" doesn't.
     */
    fun dateOf(revision: String): LocalDate? {
        val (year, month, day) = REVISION_DAY.find(revision)?.destructured
            ?: return REVISION_DAY_OF_YEAR.find(revision)?.destructured?.let { (year, day) ->
                runCatching { LocalDate.ofYearDay(year.toInt(), day.toInt()) }.getOrNull()
            }
        return runCatching { LocalDate.of(year.toInt().let { if (it < 100) 2000 + it else it }, month.toInt(), day.toInt()) }.getOrNull()
    }

    private val REVISION_DAY = Regex("(?<!\\d)((?:20)?\\d\\d)[.-](\\d\\d)[.-](\\d\\d)(?!\\d)")
    private val REVISION_DAY_OF_YEAR = Regex("(?<!\\d)(20\\d\\d)-(\\d{3})(?!\\d)")
}
