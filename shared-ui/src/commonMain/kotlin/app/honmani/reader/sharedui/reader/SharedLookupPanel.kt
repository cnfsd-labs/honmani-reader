package app.honmani.reader.sharedui.reader

import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.sharedui.resources.listen_failed
import app.honmani.reader.sharedui.resources.lookup_choose_meaning
import app.honmani.reader.sharedui.resources.manga_saved_question
import app.honmani.reader.sharedui.resources.review_lookups_all
import app.honmani.reader.sharedui.resources.review_lookups_starred
import app.honmani.reader.ui.anki.label
import app.honmani.reader.ui.anki.rememberAnkiEnabled
import app.honmani.reader.ui.reader.LocalShowPitch
import app.honmani.reader.ui.review.PanelMeaningDialog
import app.honmani.reader.anki.firstMeaning
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.DisposableEffect
import app.honmani.reader.ui.anki.problemNotice
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.anki.CardContent
import app.honmani.reader.anki.cardGlossary
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.review.PanelReviewUndo
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.LookupUndo
import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.LookupResult
import app.honmani.reader.lookup.RubySpan
import app.honmani.reader.lookup.SentenceContext
import app.honmani.reader.lookup.SoundEffect
import app.honmani.reader.lookup.UnknownName
import app.honmani.reader.lookup.WordAtTap
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.KeyValueStore
import app.honmani.reader.sharedui.ai.AiExplainSection
import app.honmani.reader.sharedui.ai.AiExplainState
import app.honmani.reader.sharedui.app.HighlightEditor
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.MangaLookupRequest
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.action_ignore_word
import app.honmani.reader.sharedui.resources.action_listen
import app.honmani.reader.sharedui.resources.action_more_options
import app.honmani.reader.sharedui.resources.action_star_word
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.action_unignore_word
import app.honmani.reader.sharedui.resources.action_unstar_word
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.library_empty_dictionaries
import app.honmani.reader.sharedui.resources.library_empty_dictionaries_get
import app.honmani.reader.sharedui.resources.lookup_failed
import app.honmani.reader.sharedui.resources.lookup_known
import app.honmani.reader.sharedui.resources.lookup_mark_known
import app.honmani.reader.sharedui.resources.lookup_maybe_name
import app.honmani.reader.sharedui.resources.lookup_no_dictionaries
import app.honmani.reader.sharedui.resources.lookup_probably_sound
import app.honmani.reader.sharedui.resources.manga_reread
import app.honmani.reader.sharedui.resources.manga_reread_failed
import app.honmani.reader.sharedui.resources.manga_reread_running
import app.honmani.reader.sharedui.resources.manga_words_hint
import app.honmani.reader.sharedui.resources.panel_review_next_in_days
import app.honmani.reader.sharedui.resources.panel_review_next_tomorrow
import app.honmani.reader.ui.anki.ankiResultText
import app.honmani.reader.ui.reader.Detail
import app.honmani.reader.ui.reader.HighlightBar
import app.honmani.reader.ui.reader.LookupGroupItem
import app.honmani.reader.ui.reader.TapLookup
import app.honmani.reader.ui.reader.nothingFoundMessage
import app.honmani.reader.ui.reader.underWord
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Width clamping and persistence for the resizable desktop/expanded lookup side pane. */
object LookupPaneSizing {
    const val MIN_WIDTH_DP = 280
    const val MAX_WIDTH_DP = 560
    const val DEFAULT_WIDTH_DP = 380
    const val KEY_WIDTH_DP = "desktop_lookup_pane_width_dp"

    fun clampWidthDp(dp: Int): Int = dp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP)

    fun clampWidthDp(dp: Float): Float = dp.coerceIn(MIN_WIDTH_DP.toFloat(), MAX_WIDTH_DP.toFloat())

    fun loadWidthDp(store: KeyValueStore): Int =
        clampWidthDp(store.getInt(KEY_WIDTH_DP, DEFAULT_WIDTH_DP))

    fun saveWidthDp(store: KeyValueStore, dp: Int): Int {
        val clamped = clampWidthDp(dp)
        store.edit { putInt(KEY_WIDTH_DP, clamped) }
        return clamped
    }
}

/** Input payload for [SharedLookupPanel]. */
data class LookupRequest(
    val text: String,
    val sentence: String = "",
    val sentenceOffset: Int = 0,
    val previousSentence: String = "",
    val beforeSentences: List<String> = emptyList(),
    val afterSentences: List<String> = emptyList(),
    val ruby: List<RubySpan> = emptyList(),
    val bookId: Long? = null,
    val bookTitle: String? = null,
    val position: Long? = null,
    val manga: MangaPlace? = null,
    val origin: LookupOrigin = LookupOrigin.READER,
    /** Chosen by dragging over it: the word is only shown, and saved once the reader does something with it. */
    val bySelection: Boolean = false,
    val panelImage: suspend () -> ByteArray? = { null },
    val onRereadBubble: (suspend (MangaOcrSource) -> String?)? = null,
)

/** Shorter than this a speech bubble is often a single word. */
private const val HINT_FROM = 6

/** What the panel showed last. */
private class ShownWord {
    var result: LookupResult? = null
    var groups: List<LookupGroup> = emptyList()
}

private data class LookupStackEntry(
    val text: String,
    val ruby: List<RubySpan> = emptyList(),
    /** Where [text] starts in the request's sentence; only the first entry comes from there. */
    val sentenceOffset: Int = 0,
)

/** A lookup while others are opened from it: what it found, what of it was open, and how far it was scrolled. */
private class LookupPlace(val depth: Int, val query: LookupStackEntry) {
    var result: LookupResult? = null
    var groups: List<LookupGroup> = emptyList()
    var maybeName: String? = null
    val details = mutableStateMapOf<Int, Detail>()
    val list = LazyListState()
}

/** Buttons of what holds the panel, drawn in its first row (the manga viewer's "read again" and Close). */
internal val LocalPanelActions = compositionLocalOf<(@Composable () -> Unit)?> { null }

/** Reading a speech bubble again: at the end of the word's menu, and a button of its own where no word was found. */
internal class BubbleReread(val readBy: String, val ways: List<BubbleRereadWay>)

internal class BubbleRereadWay(val label: String, val onClick: () -> Unit)

/** Set to true while a dialog lies over an open book on the desktop, whose page is a window above everything drawn; null elsewhere. */
internal val LocalPageCovered = compositionLocalOf<MutableState<Boolean>?> { null }

/** Hides the desktop's open book while this is shown, for a dialog from the panel beside it. */
@Composable
internal fun CoverPage() {
    val covered = LocalPageCovered.current
    DisposableEffect(covered) {
        covered?.value = true
        onDispose { covered?.value = false }
    }
}

internal val LocalBubbleReread = compositionLocalOf<BubbleReread?> { null }

/** Opens the dictionaries, for a lookup that finds none installed. */
val LocalOpenDictionaries = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Whether the looked-up text is worth a title: not while it is only the end (or all) of the sentence shown below it. */
internal fun titleAddsToSentence(query: String, sentence: String, nested: Boolean): Boolean =
    nested || !sentence.endsWith(query) || sentence.isBlank()

/** The first letter or digit of [text] from [from] on, past brackets, dots and spaces; [from] if there is none. */
internal fun firstLookupOffset(text: String, from: Int = 0): Int {
    val start = from.coerceIn(0, text.length)
    var i = start
    while (i < text.length) {
        val codePoint = text.codePointAt(i)
        if (Character.isLetterOrDigit(codePoint)) return i
        i += Character.charCount(codePoint)
    }
    return start
}

/**
 * Adaptive Honmani dictionary lookup panel:
 * - On [LayoutMode.Compact]: bottom sheet with drag handle and bounded height.
 * - On [LayoutMode.Expanded]: resizable side pane (`280.dp..560.dp`, persisted via `deviceStore`).
 */
@Composable
fun SharedLookupPanel(
    request: LookupRequest,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    resolveAiContext: (suspend () -> AiSentenceContext)? = null,
    /** The word found in the sentence itself, for marking it there: its start and its number of characters. */
    onWordFound: (start: Int, length: Int) -> Unit = { _, _ -> },
    /** Runs the action once Anki can take cards: Android asks for AnkiDroid's permission first. */
    whenAnkiReady: (action: () -> Unit) -> Unit = { it() },
    /** The highlight colours for the text looked up, and what was done with them last; null: no highlighting. */
    highlights: HighlightEditor? = null,
    highlightTap: TapLookup? = null,
) {
    val container = LocalHonmaniContainer.current
    val layoutMode = LocalLayoutMode.current
    val actions = LocalPlatformActions.current
    val ankiProblem = actions.ankiProblem
    val scope = rememberCoroutineScope()

    val showPrevSentence by container.appearanceSettings.showPreviousSentence.collectAsState()
    val textPercent by container.appearanceSettings.lookupTextPercent.collectAsState()
    val aiEnabled by container.aiSettings.enabled.collectAsState()
    val aiHasKey by container.aiSettings.hasDedicatedKey.collectAsState()
    val aiReusesKey by container.aiSettings.reuseGoogleCloudKey.collectAsState()
    // Decrypts the key: not at every recomposition.
    val aiConfigured = remember(aiEnabled, aiHasKey, aiReusesKey) { container.aiSettings.isConfigured }

    val stack = remember(request) {
        mutableStateListOf(LookupStackEntry(request.text, request.ruby, request.sentenceOffset))
    }
    val currentQuery = stack.last()
    val sentenceOffset = stack.first().sentenceOffset
    // The word looked up in the sentence itself, for the AI: not the ones followed from there.
    var sentenceWord by remember(request) { mutableStateOf<String?>(null) }

    // Few find out by themselves that every word of a bubble can be tapped.
    val wordsHint = remember(request) {
        request.manga != null && request.sentence.length > HINT_FROM && container.mangaShelfSettings.takeWordsHint()
    }

    // Whether every word looked up is wanted as a flashcard: asked at the first one saved from a manga.
    var asksSaved by remember(request) { mutableStateOf(false) }

    // Back from a word looked up inside another one, the first is as it was left: what was open, and where.
    val places = remember(request) { ArrayList<LookupPlace>() }
    val depth = stack.size
    val place = remember(places, currentQuery, depth) {
        places.removeAll { it.depth > depth || (it.depth == depth && it.query != currentQuery) }
        places.find { it.depth == depth } ?: LookupPlace(depth, currentQuery).also(places::add)
    }

    // The word before stays until the next one of the sentence is found: an empty panel in between made it jump.
    val shown = remember { ShownWord() }
    val held = shown.takeIf { stack.size == 1 && place.result == null }
    var loading by remember(request, currentQuery) { mutableStateOf(place.result == null) }
    var failed by remember(request, currentQuery) { mutableStateOf(false) }
    // The word found for each text followed: a definition is looked up from the tap to its end.
    val followed = remember(request) { mutableStateMapOf<LookupStackEntry, String>() }
    var maybeName by remember(request, currentQuery) { mutableStateOf(place.maybeName) }
    var isSound by remember(request, currentQuery) { mutableStateOf(false) }
    var result by remember(request, currentQuery) { mutableStateOf(place.result ?: held?.result) }
    var groups by remember(request, currentQuery) { mutableStateOf(place.groups.ifEmpty { held?.groups.orEmpty() }) }
    // The word whose meaning is being chosen, and the meanings chosen since the panel is there.
    var choosing by remember { mutableStateOf<LookupGroup?>(null) }
    val meanings = remember { mutableStateMapOf<String, String>() }
    var starredKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var learnedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var ignoredKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var inAnkiKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var primaryUndo by remember(request, sentenceOffset) { mutableStateOf<LookupUndo?>(null) }
    /** The word of this tap that was saved: the first result, or the one the reader chose instead ([savedInstead]). */
    var savedKey by remember(request, sentenceOffset) { mutableStateOf<String?>(null) }
    var savedInstead by remember(request, sentenceOffset) { mutableStateOf(false) }
    var dueKeys by remember(request, currentQuery) { mutableStateOf<Set<String>>(emptySet()) }
    var gradedKeys by remember(request, currentQuery) { mutableStateOf<Map<String, PanelReviewUndo>>(emptyMap()) }
    var statusMessage by remember(request, currentQuery) { mutableStateOf<String?>(null) }
    /** Takes back what [statusMessage] tells of. */
    var statusUndo by remember(request, currentQuery) { mutableStateOf<(() -> Unit)?>(null) }
    var rereading by remember(request) { mutableStateOf(false) }
    // As over a book: the best match open, the others a line each.
    val details = place.details
    val showPitch by container.appearanceSettings.showPitch.collectAsState()
    val fullMeanings by container.appearanceSettings.fullMeanings.collectAsState()
    fun detailOf(index: Int): Detail = details[index] ?: if (index == 0) (if (fullMeanings) Detail.FULL else Detail.BRIEF) else Detail.FOLDED

    // What was started here is not heard on after the panel is gone.
    var spoke by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (spoke) container.wordAudio.stop() } }

    fun say(play: suspend () -> VoiceProblem?) {
        spoke = true
        scope.launch {
            val problem = play() ?: return@launch
            statusUndo = null
            statusMessage = getString(Res.string.listen_failed, getString(problem.label()))
        }
    }

    fun pushNested(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || trimmed == stack.lastOrNull()?.text) return
        stack.add(LookupStackEntry(trimmed))
    }

    /** Looks up the word at [offset] of the sentence instead: a speech bubble has many words. */
    fun lookUpInSentence(offset: Int) {
        val start = firstLookupOffset(request.sentence, offset)
        if (start >= request.sentence.length || (start == sentenceOffset && stack.size == 1)) return
        if (request.manga != null) container.mangaShelfSettings.wordsHintDone()
        stack.clear()
        stack.add(LookupStackEntry(request.sentence.substring(start), sentenceOffset = start))
    }

    PlatformBackHandler(enabled = true) {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        } else {
            onClose()
        }
    }

    LaunchedEffect(request, currentQuery) {
        val again = place.result != null
        loading = !again
        statusMessage = null
        statusUndo = null
        isSound = stack.size == 1 && request.manga != null && SoundEffect.isSound(request.sentence)
        if (isSound) {
            result = null
            groups = emptyList()
            loading = false
            return@LaunchedEffect
        }
        val (lookupResult, grouped) = try {
            withContext(Dispatchers.IO) {
                val direct = container.dictionaryLookup.lookup(currentQuery.text, currentQuery.ruby)
                val found = if (stack.size == 1 && request.manga != null) drawnTwice(container, currentQuery.text, request.sentence, direct) else direct
                val inSentence = if (stack.size == 1) SentenceContext.apply(found, request.sentence, sentenceOffset) else found
                inSentence to LookupGroups.from(inSentence)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A damaged dictionary row must not take the app down.
            HonmaniLog.w("Honmani.lookup", "The lookup failed", e)
            failed = true
            loading = false
            return@LaunchedEffect
        }
        // 修 of 研修医 is in no dictionary by itself: the word around it is meant.
        if (grouped.isEmpty() && stack.size == 1 && !request.bySelection) {
            val start = withContext(Dispatchers.IO) {
                WordAtTap.start(request.sentence, sentenceOffset) { text ->
                    container.dictionaryLookup.lookup(text).entries.firstOrNull()?.source?.length ?: 0
                }
            }
            if (start < sentenceOffset) {
                lookUpInSentence(start)
                return@LaunchedEffect
            }
        }
        // 藤 of 斉藤 is no word of this sentence.
        maybeName = if (stack.size == 1 && !request.bySelection && (grouped.firstOrNull()?.source?.length ?: 0) <= 1) {
            withContext(Dispatchers.IO) {
                UnknownName.at(request.sentence, sentenceOffset) { text ->
                    container.dictionaryLookup.lookup(text).entries.firstOrNull()?.source?.length ?: 0
                }
            }
        } else {
            null
        }
        result = lookupResult
        grouped.firstOrNull()?.let { followed[currentQuery] = it.expression }
        groups = grouped
        shown.result = lookupResult
        shown.groups = grouped
        place.result = lookupResult
        place.groups = grouped
        place.maybeName = maybeName
        loading = false
        if (stack.size == 1) {
            sentenceWord = grouped.firstOrNull()?.expression
            grouped.firstOrNull()?.let { onWordFound(sentenceOffset, it.source.length) }
        }

        val pairs = grouped.map { it.expression to it.reading }
        if (pairs.isNotEmpty()) {
            val top = grouped.first()
            // Coming back to it is no second lookup.
            if (!again && stack.size == 1 && request.origin == LookupOrigin.READER && !request.bySelection && maybeName == null && !LookupGroups.isGrammarWord(top) &&
                !LookupGroups.isLeftover(top, request.sentence, sentenceOffset) && !(request.manga != null && SoundEffect.isDrawnSound(request.sentence))
            ) {
                // Also when the next word is tapped meanwhile: half a record could not be taken back.
                val recorded = withContext(Dispatchers.IO + NonCancellable) {
                    container.lookupRecorder.recordTap(lookedUp(top, request, sentenceOffset).copy(isName = top.isName))
                }
                primaryUndo = recorded
                savedKey = WordRepository.key(top.expression, top.reading)
                container.keepPicture(request, sentenceOffset, top.source)
                // Books say it in the page.
                val reviews = container.reviewSettings
                if (request.manga != null && !reviews.askedLookups.value && !reviews.newStarredOnly.value && container.savedWordsHint.take()) asksSaved = true
            }
            val (starred, learned, ignored, inAnki, due) = withContext(Dispatchers.IO) {
                val s = container.wordRepository.starredAmong(pairs)
                val l = container.wordRepository.learnedAmong(pairs)
                val ig = container.wordRepository.ignoredAmong(pairs)
                val ak = container.wordRepository.inAnki(pairs.map { it.first })
                val dueSet = pairs.mapNotNullTo(HashSet()) { (expr, read) ->
                    if (container.panelReview.isDue(expr, read, primaryUndo)) WordRepository.key(expr, read) else null
                }
                LookupBadges(s, l, ig, ak, dueSet)
            }
            starredKeys = starred
            learnedKeys = learned
            ignoredKeys = ignored
            inAnkiKeys = inAnki
            dueKeys = due
            pairs.firstOrNull()?.let { (expression, reading) ->
                val key = WordRepository.key(expression, reading)
                if (key !in inAnki && container.ankiExporter.hasNote(expression, reading)) inAnkiKeys = inAnkiKeys + key
            }
        }
    }

    // Kept here, not in the list: a list forgets what is scrolled out of sight, and the answer with it.
    val aiContext = remember(request, sentenceWord) {
        AiSentenceContext(
            selectedSentence = request.sentence,
            beforeSentences = request.beforeSentences.ifEmpty {
                listOfNotNull(request.previousSentence.takeIf { it.isNotBlank() })
            },
            afterSentences = request.afterSentences,
            targetWord = sentenceWord ?: request.text,
        )
    }
    val aiState = remember(aiContext) { AiExplainState(aiContext) }

    val density = LocalDensity.current
    val textDensity = remember(density, textPercent) { Density(density.density, density.fontScale * textPercent / 100f) }
    val panelBody: @Composable () -> Unit = {
        CompositionLocalProvider(LocalDensity provides textDensity, LocalShowPitch provides showPitch) { Column(modifier = Modifier.fillMaxWidth()) {
            // Top bar: Back (nested), query title, optional reread, Close. The title is left out while it would only
            // repeat the sentence below it, and the whole bar where nothing else is in it.
            val titleShown = titleAddsToSentence(currentQuery.text, request.sentence, nested = stack.size > 1)
            val actions = LocalPanelActions.current
            // With the host's buttons in the first row, the sentence stands beside them and stays there.
            val sentenceOnTop = actions != null && stack.size == 1 && request.sentence.isNotBlank()
            val sentenceCard: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (showPrevSentence && request.previousSentence.isNotBlank()) {
                        Text(
                            text = request.previousSentence,
                            style = MaterialTheme.typography.bodySmall.ja(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SentenceContextCard(
                        sentence = request.sentence,
                        highlightStart = sentenceOffset,
                        highlightLength = if (loading) 0 else groups.firstOrNull()?.source?.length ?: 0,
                        // Not ::lookUpInSentence: the one of a newer request counts as equal, and the old one would stay.
                        onTapSentence = { offset -> lookUpInSentence(offset) },
                        onSpeakSentence = { say { container.wordAudio.playSentence(request.sentence) } },
                    )
                    // One thing at a time; the hint comes again.
                    if (wordsHint && !asksSaved) {
                        Text(
                            text = stringResource(Res.string.manga_words_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (asksSaved) {
                        fun answer(onlyStarred: Boolean) {
                            asksSaved = false
                            container.reviewSettings.answerLookups(onlyStarred)
                        }
                        Text(stringResource(Res.string.manga_saved_question), style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { answer(onlyStarred = false) }) { Text(stringResource(Res.string.review_lookups_all)) }
                            TextButton(onClick = { answer(onlyStarred = true) }) { Text(stringResource(Res.string.review_lookups_starred)) }
                        }
                    }
                }
            }
            if (sentenceOnTop) {
                Row(
                    // Below the handle of a sheet no more room is needed.
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = if (layoutMode == LayoutMode.Expanded) 12.dp else 0.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { sentenceCard() }
                    actions()
                }
            } else if (!embedded || titleShown || actions != null) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stack.size > 1) {
                    IconButton(onClick = { stack.removeAt(stack.lastIndex) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.action_back))
                    }
                }
                if (stack.size > 1) {
                    // The words followed so far: any of them is one tap away, not only the last one.
                    val scroll = rememberScrollState(Int.MAX_VALUE)
                    LaunchedEffect(stack.size) { scroll.scrollTo(Int.MAX_VALUE) }
                    Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                        stack.forEachIndexed { i, entry ->
                            val last = i == stack.lastIndex
                            if (i > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = followed[entry] ?: entry.text,
                                style = MaterialTheme.typography.titleMedium.ja(),
                                color = if (last) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier
                                    .clickable(enabled = !last, role = Role.Button) { while (stack.lastIndex > i) stack.removeAt(stack.lastIndex) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (titleShown) currentQuery.text else "",
                        style = MaterialTheme.typography.titleMedium.ja(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                }
                if (!embedded && request.onRereadBubble != null && aiConfigured) {
                    TextButton(
                        onClick = {
                            if (rereading) return@TextButton
                            rereading = true
                            scope.launch {
                                val reread = runCatching { request.onRereadBubble.invoke(MangaOcrSource.AI_VISION) }.getOrNull()
                                if (!reread.isNullOrBlank()) {
                                    stack.clear()
                                    stack.add(LookupStackEntry(reread))
                                } else {
                                    statusUndo = null
                                    statusMessage = getString(Res.string.manga_reread_failed)
                                }
                                rereading = false
                            }
                        },
                        enabled = !rereading,
                    ) {
                        Text(stringResource(if (rereading) Res.string.manga_reread_running else Res.string.manga_reread))
                    }
                }
                actions?.invoke()
                if (!embedded) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.action_close))
                    }
                }
            }

            if (!sentenceOnTop && (!embedded || titleShown)) HorizontalDivider()

            if (stack.size == 1) highlights?.let { editor ->
                editor.controls(highlightTap)?.takeUnless { it.underWord && !loading && groups.isNotEmpty() }?.let {
                    Spacer(Modifier.height(8.dp))
                    HighlightBar(it)
                }
                editor.done?.let { done ->
                    Row(modifier = Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(done.message), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = done.undo) { Text(stringResource(Res.string.action_undo)) }
                    }
                }
            }

            statusMessage?.let { msg ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f, fill = false).padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    statusUndo?.let { undo -> TextButton(onClick = undo) { Text(stringResource(Res.string.action_undo)) } }
                }
            }

            LazyColumn(
                state = place.list,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = layoutMode == LayoutMode.Expanded),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!sentenceOnTop && stack.size == 1 && request.sentence.isNotBlank()) {
                    item(key = "sentence_context") { sentenceCard() }
                }

                val res = result
                if (loading && groups.isEmpty()) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            MotionSpinner()
                        }
                    }
                } else if (failed) {
                    item(key = "failed") {
                        Text(
                            text = stringResource(Res.string.lookup_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (res != null && !res.dictionariesAvailable) {
                    item(key = "no_dicts") {
                        val open = LocalOpenDictionaries.current
                        Column {
                            Text(
                                text = stringResource(if (open == null) Res.string.lookup_no_dictionaries else Res.string.library_empty_dictionaries),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (open != null) {
                                Button(onClick = open, modifier = Modifier.padding(top = 12.dp)) {
                                    Text(stringResource(Res.string.library_empty_dictionaries_get))
                                }
                            }
                        }
                    }
                } else if (groups.isEmpty()) {
                    item(key = "no_results") {
                        Column {
                            Text(
                                text = if (isSound || (request.manga != null && SoundEffect.mayBeSound(currentQuery.text))) stringResource(Res.string.lookup_probably_sound, currentQuery.text) else nothingFoundMessage(currentQuery.text, currentQuery.text),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // A misread bubble often is why.
                            LocalBubbleReread.current?.let { RereadButton(it) }
                        }
                    }
                } else {
                    maybeName?.let { name ->
                        item(key = "maybe_name") {
                            Text(
                                stringResource(Res.string.lookup_maybe_name, name),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                    }
                    itemsIndexed(
                        items = groups,
                        key = { _, it -> "${it.expression}\u0000${it.reading}" },
                    ) { index, group ->
                        val wordKey = WordRepository.key(group.expression, group.reading)
                        val isStarred = wordKey in starredKeys
                        val isLearned = wordKey in learnedKeys
                        val isIgnored = wordKey in ignoredKeys
                        val detail = detailOf(index)
                        if (index > 0 && (detail != Detail.FOLDED || detailOf(index - 1) != Detail.FOLDED)) {
                            HorizontalDivider(
                                modifier = Modifier.padding(bottom = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (LocalEInk.current) 1f else 0.45f),
                            )
                        }
                        WordEntry(
                            group = group,
                            detail = detail,
                            onDetail = { details[index] = it },
                            metIn = request.sentence.takeIf { index == 0 && stack.size == 1 && it.isNotBlank() },
                            underMeanings = if (index == 0 && stack.size == 1) {
                                highlights?.controls(highlightTap)?.takeIf { it.underWord }?.let { { HighlightBar(it, inset = 0.dp) } }
                            } else {
                                null
                            },
                            isStarred = isStarred,
                            isLearned = isLearned,
                            isIgnored = isIgnored,
                            isInAnki = wordKey in inAnkiKeys,
                            isDue = wordKey in dueKeys && wordKey !in gradedKeys,
                            reviewUndo = gradedKeys[wordKey],
                            onSpeak = { say { container.sayWord(group.expression, group.reading) } },
                            saved = savedInstead && wordKey == savedKey,
                            insteadOfSaved = savedKey != null,
                            onSaveThis = if (index > 0 && stack.size == 1 && request.origin == LookupOrigin.READER && !request.bySelection && wordKey != savedKey) {
                                {
                                    val before = primaryUndo
                                    // A word that was starred, sent to Anki or answered was meant, too.
                                    val meant = savedKey?.let { it in starredKeys || it in inAnkiKeys || it in gradedKeys } == true
                                    savedKey = wordKey
                                    savedInstead = true
                                    scope.launch {
                                        primaryUndo = withContext(Dispatchers.IO + NonCancellable) {
                                            container.lookupRecorder.keepLast()
                                            if (before != null && !meant) container.lookupRecorder.undo(before)
                                            container.lookupRecorder.record(lookedUp(group, request, sentenceOffset).copy(isName = group.isName))
                                        }
                                        container.keepPicture(request, sentenceOffset, group.source)
                                    }
                                }
                            } else {
                                null
                            },
                            cardMeaning = meanings[wordKey],
                            onChooseMeaning = if (group.firstMeaning().isEmpty()) null else ({ choosing = group }),
                            onToggleStar = {
                                scope.launch {
                                    ensureWordSaved(container, group, request, sentenceOffset)
                                    val next = !isStarred
                                    withContext(Dispatchers.IO) {
                                        container.wordRepository.setStarred(group.expression, group.reading, next)
                                    }
                                    starredKeys = if (next) starredKeys + wordKey else starredKeys - wordKey
                                    if (next) ignoredKeys = ignoredKeys - wordKey
                                }
                            },
                            onToggleLearned = {
                                scope.launch {
                                    ensureWordSaved(container, group, request, sentenceOffset)
                                    val next = !isLearned
                                    withContext(Dispatchers.IO) {
                                        if (next) {
                                            container.wordRepository.markKnown(group.expression, group.reading)
                                        } else {
                                            container.wordRepository.markLearning(group.expression, group.reading)
                                        }
                                    }
                                    learnedKeys = if (next) learnedKeys + wordKey else learnedKeys - wordKey
                                }
                            },
                            onToggleIgnored = {
                                scope.launch {
                                    ensureWordSaved(container, group, request, sentenceOffset)
                                    val next = !isIgnored
                                    withContext(Dispatchers.IO) {
                                        container.wordRepository.setIgnored(group.expression, group.reading, next)
                                    }
                                    ignoredKeys = if (next) ignoredKeys + wordKey else ignoredKeys - wordKey
                                }
                            },
                            onAddToAnki = {
                                whenAnkiReady {
                                    scope.launch {
                                        ensureWordSaved(container, group, request, sentenceOffset)
                                        val tempPicture = request.panelImage()?.let { bytes ->
                                            withContext(Dispatchers.IO) {
                                                runCatching {
                                                    File.createTempFile("honmani_manga_panel_", ".jpg").apply {
                                                        writeBytes(bytes)
                                                    }
                                                }.getOrNull()
                                            }
                                        }
                                        try {
                                            val senses = group.sections.firstOrNull()?.senses?.map { it.glosses }
                                                ?.filter { it.isNotEmpty() }.orEmpty()
                                            val content = CardContent(
                                                expression = group.expression,
                                                reading = group.reading,
                                                senses = senses,
                                                sentence = request.sentence,
                                                surfaceStart = sentenceOffset,
                                                surfaceEnd = (sentenceOffset + group.source.length)
                                                    .coerceAtMost(request.sentence.length),
                                                bookTitle = request.bookTitle,
                                                bookId = request.bookId,
                                                pitches = group.pitches,
                                                frequency = group.frequencies.firstOrNull()?.label,
                                                glossary = group.cardGlossary(),
                                                pictureFile = tempPicture,
                                            )
                                            val outcome = container.ankiExporter.add(content)
                                            if (outcome is AnkiResult.Added || outcome == AnkiResult.AlreadyInAnki) {
                                                inAnkiKeys = inAnkiKeys + wordKey
                                            }
                                            val problem = outcome.problemNotice()
                                            if (problem != null) ankiProblem.value = problem else statusMessage = ankiResultText(group.expression, outcome)
                                            statusUndo = (outcome as? AnkiResult.Added)?.let { added ->
                                                {
                                                    statusUndo = null
                                                    scope.launch {
                                                        if (container.ankiExporter.takeBack(group.expression, group.reading, added.noteId)) {
                                                            inAnkiKeys = inAnkiKeys - wordKey
                                                            statusMessage = null
                                                        } else {
                                                            statusMessage = ankiResultText(group.expression, AnkiResult.NotTakenBack)
                                                        }
                                                    }
                                                }
                                            }
                                        } finally {
                                            tempPicture?.delete()
                                        }
                                    }
                                }
                            },
                            onGradeDue = { gotIt ->
                                scope.launch {
                                    val undo = withContext(Dispatchers.IO) {
                                        container.lookupRecorder.keepLast()
                                        container.panelReview.grade(group.expression, group.reading, gotIt, primaryUndo)
                                    }
                                    if (undo != null) {
                                        container.uiSounds.play(if (gotIt) UiSound.GOT_IT else UiSound.FORGOT)
                                        gradedKeys = gradedKeys + (wordKey to undo)
                                        if (undo.markedLearned) {
                                            learnedKeys = learnedKeys + wordKey
                                        }
                                    }
                                }
                            },
                            onUndoDue = { undo ->
                                scope.launch {
                                    withContext(Dispatchers.IO) { container.panelReview.undo(undo) }
                                    gradedKeys = gradedKeys - wordKey
                                    if (undo.markedLearned) {
                                        learnedKeys = learnedKeys - wordKey
                                    }
                                }
                            },
                            onLookupJapanese = { query -> pushNested(query) },
                        )
                    }
                }

                if (request.sentence.isNotBlank()) {
                    item(key = "ai_explain") {
                        AiExplainSection(
                            context = aiContext,
                            state = aiState,
                            scope = scope,
                            aiSettings = container.aiSettings,
                            geminiClient = container.geminiClient,
                            onLookupJapanese = { query -> pushNested(query) },
                            resolveContext = resolveAiContext,
                        )
                    }
                }
            }
        } }
    }

    choosing?.let { group ->
        CoverPage()
        PanelMeaningDialog(
            expression = group.expression,
            reading = group.reading,
            first = group.firstMeaning(),
            onSave = { meaning ->
                choosing = null
                meanings[WordRepository.key(group.expression, group.reading)] = meaning
                scope.launch {
                    ensureWordSaved(container, group, request, sentenceOffset)
                    withContext(Dispatchers.IO) { container.wordRepository.setGloss(group.expression, group.reading, meaning) }
                }
            },
            onDismiss = { choosing = null },
        )
    }

    if (embedded) {
        Box(
            modifier = if (layoutMode == LayoutMode.Expanded) {
                modifier.fillMaxSize()
            } else {
                modifier.fillMaxWidth()
            },
        ) {
            panelBody()
        }
    } else if (layoutMode == LayoutMode.Expanded) {
        var widthDp by remember {
            mutableFloatStateOf(LookupPaneSizing.loadWidthDp(container.deviceStore).toFloat())
        }
        Surface(
            modifier = modifier
                .fillMaxHeight()
                .width(widthDp.roundToInt().dp),
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            Row(modifier = Modifier.fillMaxHeight()) {
                // Draggable left splitter handle
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    val deltaDp = with(density) { dragAmount.toDp().value }
                                    widthDp = LookupPaneSizing.clampWidthDp(widthDp - deltaDp)
                                },
                                onDragEnd = {
                                    LookupPaneSizing.saveWidthDp(container.deviceStore, widthDp.roundToInt())
                                },
                                onDragCancel = {
                                    LookupPaneSizing.saveWidthDp(container.deviceStore, widthDp.roundToInt())
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(MaterialTheme.colorScheme.outline),
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    panelBody()
                }
            }
        }
    } else {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 520.dp),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onClose)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }
                panelBody()
            }
        }
    }
}

/**
 * Convenience entry point for manga bubble lookups: runs dictionary lookup on [request.text],
 * passes surrounding bubble context to [AiExplainSection], and attaches [request.panelImage]
 * as a cropped panel image when exporting to Anki.
 */
@Composable
fun SharedLookupPanelForManga(
    request: MangaLookupRequest,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = true,
    whenAnkiReady: (action: () -> Unit) -> Unit = { it() },
    /** The highlight colours for the text looked up, and what was done with them last; null: no highlighting. */
    highlights: HighlightEditor? = null,
    highlightTap: TapLookup? = null,
) {
    val offset = remember(request.sentence, request.wordStart) { firstLookupOffset(request.sentence, request.wordStart) }
    val lookupRequest = remember(request) {
        LookupRequest(
            text = request.sentence.substring(offset).ifEmpty { request.text },
            sentence = request.sentence,
            sentenceOffset = offset,
            beforeSentences = request.beforeSentences,
            afterSentences = request.afterSentences,
            bookTitle = request.seriesTitle,
            manga = MangaPlace(request.seriesId, request.chapterKey, request.pageIndex),
            origin = LookupOrigin.READER,
            panelImage = request.panelImage,
            onRereadBubble = request.onRereadBubble,
        )
    }
    SharedLookupPanel(
        request = lookupRequest,
        onClose = onClose,
        modifier = modifier,
        embedded = embedded,
        onWordFound = request.onWordFound,
        whenAnkiReady = whenAnkiReady,
    )
}

@Composable
private fun SentenceContextCard(
    sentence: String,
    highlightStart: Int,
    highlightLength: Int,
    onTapSentence: (offset: Int) -> Unit,
    onSpeakSentence: () -> Unit,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val currentOnTap by rememberUpdatedState(onTapSentence)
    val primaryColor = MaterialTheme.colorScheme.primary
    val annotated = remember(sentence, highlightStart, highlightLength, primaryColor) {
        buildAnnotatedString {
            val start = highlightStart.coerceIn(0, sentence.length)
            val end = (start + highlightLength).coerceIn(start, sentence.length)
            if (start > 0) append(sentence.substring(0, start))
            if (end > start) {
                withStyle(SpanStyle(color = primaryColor, fontWeight = FontWeight.SemiBold)) {
                    append(sentence.substring(start, end))
                }
            }
            if (end < sentence.length) append(sentence.substring(end))
        }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodyLarge.ja(),
                onTextLayout = { layout = it },
                modifier = Modifier.weight(1f).pointerInput(Unit) {
                    detectTapGestures { tap ->
                        val text = layout ?: return@detectTapGestures
                        val line = text.getLineForVerticalPosition(tap.y)
                        // The character under the finger, where the offset is the nearest gap between two.
                        val near = text.getOffsetForPosition(tap)
                        val at = if (near > text.getLineStart(line) && tap.x < text.getHorizontalPosition(near, true)) near - 1 else near
                        currentOnTap(at)
                    }
                },
            )
            IconButton(onClick = onSpeakSentence) {
                Icon(
                    painter = painterResource(Res.drawable.ic_listen),
                    contentDescription = stringResource(Res.string.action_listen),
                )
            }
        }
    }
}

/** ゴシ alone in a drawing: ゴシゴシ, if the dictionary has that ([SoundEffect.doubled]). A katakana word of its own (ガチ, "serious") follows it. */
private suspend fun drawnTwice(container: app.honmani.reader.sharedui.platform.HonmaniContainer, text: String, sentence: String, direct: LookupResult): LookupResult {
    val doubled = SoundEffect.doubled(text)?.takeIf { text == sentence.trim() } ?: return direct
    val twice = container.dictionaryLookup.lookup(doubled)
    val found = twice.entries.filter { it.source == doubled }
    if (found.isEmpty()) return direct
    // The page shows it once.
    return twice.copy(entries = found.map { it.copy(source = text) } + direct.entries.filter { it.source == text && it.term.expression == text })
}

/** One result, drawn as over a book ([LookupGroupItem]), with what can be done with the word in its menu. */
@Composable
private fun WordEntry(
    group: LookupGroup,
    detail: Detail,
    onDetail: (Detail) -> Unit,
    metIn: String?,
    underMeanings: (@Composable () -> Unit)?,
    isStarred: Boolean,
    isLearned: Boolean,
    isIgnored: Boolean,
    isInAnki: Boolean,
    isDue: Boolean,
    reviewUndo: PanelReviewUndo?,
    onSpeak: () -> Unit,
    saved: Boolean,
    insteadOfSaved: Boolean,
    onSaveThis: (() -> Unit)?,
    cardMeaning: String?,
    onChooseMeaning: (() -> Unit)?,
    onToggleStar: () -> Unit,
    onToggleLearned: () -> Unit,
    onToggleIgnored: () -> Unit,
    onAddToAnki: () -> Unit,
    onGradeDue: (Boolean) -> Unit,
    onUndoDue: (PanelReviewUndo) -> Unit,
    onLookupJapanese: (String) -> Unit,
) {
    val picksWords by LocalHonmaniContainer.current.reviewSettings.newStarredOnly.collectAsState()
    val showAnki = rememberAnkiEnabled()
    val starBeside = picksWords || !showAnki
    Column {
        LookupGroupItem(
            group = group,
            detail = detail,
            onDetail = onDetail,
            inAnki = isInAnki,
            adding = false,
            onAddToAnki = onAddToAnki,
            starred = isStarred,
            onLookupWord = onLookupJapanese,
            onListen = onSpeak,
            showAnki = showAnki,
            // Who picks the words to learn has the star at hand, as over a book.
            onSetStarred = if (starBeside) ({ onToggleStar() }) else null,
            due = isDue,
            saved = saved,
            onSaveThis = onSaveThis,
            insteadOfSaved = insteadOfSaved,
            onReview = onGradeDue,
            cardMeaning = cardMeaning,
            metIn = metIn,
            underMeanings = underMeanings,
            menu = {
                WordMenu(
                    listOfNotNull(
                        if (starBeside) null else WordToggle(if (isStarred) Res.string.action_unstar_word else Res.string.action_star_word, false, onToggleStar),
                        WordToggle(if (isLearned) Res.string.lookup_known else Res.string.lookup_mark_known, isLearned, onToggleLearned),
                        onChooseMeaning?.let { WordToggle(Res.string.lookup_choose_meaning, false, it) },
                        WordToggle(if (isIgnored) Res.string.action_unignore_word else Res.string.action_ignore_word, false, onToggleIgnored),
                    ),
                )
            },
        )
        if (isLearned && detail != Detail.FOLDED) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(Res.string.lookup_known), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (reviewUndo != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (reviewUndo.nextInDays <= 1) {
                        stringResource(Res.string.panel_review_next_tomorrow, group.expression)
                    } else {
                        stringResource(Res.string.panel_review_next_in_days, group.expression, reviewUndo.nextInDays)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onUndoDue(reviewUndo) }) { Text(stringResource(Res.string.action_undo)) }
            }
        }
    }
}

private class WordToggle(val label: StringResource, val on: Boolean, val onClick: () -> Unit)

@Composable
private fun WordMenu(items: List<WordToggle>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = stringResource(Res.string.action_more_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val reread = LocalBubbleReread.current
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (item in items) {
                DropdownMenuItem(
                    text = { Text(stringResource(item.label)) },
                    trailingIcon = if (item.on) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null,
                    onClick = {
                        open = false
                        item.onClick()
                    },
                )
            }
            reread?.let {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                RereadWays(it, onChosen = { open = false })
            }
        }
    }
}

/** The ways to read a bubble again, under a heading that says who read it. */
@Composable
private fun RereadWays(reread: BubbleReread, onChosen: () -> Unit) {
    Text(
        stringResource(Res.string.manga_reread),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
    )
    Text(
        reread.readBy,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
    )
    for (way in reread.ways) {
        DropdownMenuItem(
            text = { Text(way.label) },
            onClick = {
                onChosen()
                way.onClick()
            },
        )
    }
}

@Composable
private fun RereadButton(reread: BubbleReread) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(top = 4.dp)) {
        TextButton(onClick = { open = true }) { Text(stringResource(Res.string.manga_reread)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            RereadWays(reread, onChosen = { open = false })
        }
    }
}

private fun lookedUp(group: LookupGroup, request: LookupRequest, sentenceOffset: Int) = LookedUpWord(
    expression = group.expression,
    reading = group.reading,
    gloss = group.firstMeaning(),
    surface = group.source,
    sentence = request.sentence,
    surfaceStart = sentenceOffset,
    bookId = request.bookId,
    bookTitle = request.bookTitle,
    origin = request.origin,
    position = request.position,
    manga = request.manga,
)

private suspend fun ensureWordSaved(
    container: app.honmani.reader.sharedui.platform.HonmaniContainer,
    group: LookupGroup,
    request: LookupRequest,
    sentenceOffset: Int,
) {
    withContext(Dispatchers.IO) {
        container.lookupRecorder.keepLast()
        if (container.wordRepository.find(group.expression, group.reading) == null) {
            container.wordRepository.record(lookedUp(group, request, sentenceOffset))
            container.keepPicture(request, sentenceOffset, group.source)
        }
    }
}

/** The panel of a word from a manga, for its card. */
private fun app.honmani.reader.sharedui.platform.HonmaniContainer.keepPicture(request: LookupRequest, start: Int, surface: String) {
    val place = request.manga ?: return
    mangaPictures.keep(ReviewSentence(request.sentence, start, start + surface.length, request.bookId, request.bookTitle, manga = place))
}

private data class LookupBadges(
    val starred: Set<String>,
    val learned: Set<String>,
    val ignored: Set<String>,
    val inAnki: Set<String>,
    val due: Set<String>,
)
