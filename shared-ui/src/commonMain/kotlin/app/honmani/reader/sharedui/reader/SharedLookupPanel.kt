package app.honmani.reader.sharedui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.anki.CardContent
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.review.PanelReviewUndo
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.data.words.LookupUndo
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.lookup.GlossItem
import app.honmani.reader.lookup.GlossLine
import app.honmani.reader.lookup.GlossStyle
import app.honmani.reader.lookup.Inflection
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.LookupResult
import app.honmani.reader.lookup.NestedLookup
import app.honmani.reader.lookup.PitchAccent
import app.honmani.reader.lookup.RubySpan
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
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.ic_add_card
import app.honmani.reader.sharedui.resources.ic_in_anki
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.ic_star_border
import app.honmani.reader.ui.reader.HighlightBar
import app.honmani.reader.ui.reader.TapLookup
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

private data class LookupStackEntry(
    val text: String,
    val ruby: List<RubySpan> = emptyList(),
    /** Where [text] starts in the request's sentence; only the first entry comes from there. */
    val sentenceOffset: Int = 0,
)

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
    val scope = rememberCoroutineScope()

    val showPitch by container.appearanceSettings.showPitch.collectAsState()
    val showPrevSentence by container.appearanceSettings.showPreviousSentence.collectAsState()
    val textPercent by container.appearanceSettings.lookupTextPercent.collectAsState()
    val aiConfigured by container.aiSettings.enabled.collectAsState()

    val stack = remember(request) {
        mutableStateListOf(LookupStackEntry(request.text, request.ruby, request.sentenceOffset))
    }
    val currentQuery = stack.last()
    val sentenceOffset = stack.first().sentenceOffset
    // The word looked up in the sentence itself, for the AI: not the ones followed from there.
    var sentenceWord by remember(request) { mutableStateOf<String?>(null) }

    var loading by remember(currentQuery) { mutableStateOf(true) }
    var result by remember(currentQuery) { mutableStateOf<LookupResult?>(null) }
    var groups by remember(currentQuery) { mutableStateOf<List<LookupGroup>>(emptyList()) }
    var starredKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var learnedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var ignoredKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var inAnkiKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var primaryUndo by remember(request) { mutableStateOf<LookupUndo?>(null) }
    var dueKeys by remember(currentQuery) { mutableStateOf<Set<String>>(emptySet()) }
    var gradedKeys by remember(currentQuery) { mutableStateOf<Map<String, PanelReviewUndo>>(emptyMap()) }
    var statusMessage by remember(currentQuery) { mutableStateOf<String?>(null) }
    var rereading by remember(request) { mutableStateOf(false) }

    fun pushNested(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || trimmed == stack.lastOrNull()?.text) return
        stack.add(LookupStackEntry(trimmed))
    }

    /** Looks up the word at [offset] of the sentence instead: a speech bubble has many words. */
    fun lookUpInSentence(offset: Int) {
        val start = firstLookupOffset(request.sentence, offset)
        if (start >= request.sentence.length || (start == sentenceOffset && stack.size == 1)) return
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

    LaunchedEffect(currentQuery) {
        loading = true
        statusMessage = null
        val lookupResult = withContext(Dispatchers.IO) {
            container.dictionaryLookup.lookup(currentQuery.text, currentQuery.ruby)
        }
        val grouped = LookupGroups.from(lookupResult)
        result = lookupResult
        groups = grouped
        loading = false
        if (stack.size == 1) {
            sentenceWord = grouped.firstOrNull()?.expression
            grouped.firstOrNull()?.let { onWordFound(sentenceOffset, it.source.length) }
        }

        val pairs = grouped.map { it.expression to it.reading }
        if (pairs.isNotEmpty()) {
            val top = grouped.first()
            if (stack.size == 1 && request.origin == LookupOrigin.READER && !request.bySelection) {
                val firstGloss = top.sections.firstOrNull()?.senses?.firstOrNull()?.glosses?.joinToString("; ").orEmpty()
                val recorded = withContext(Dispatchers.IO) {
                    container.lookupRecorder.record(
                        LookedUpWord(
                            expression = top.expression,
                            reading = top.reading,
                            gloss = firstGloss,
                            surface = top.source,
                            sentence = request.sentence,
                            surfaceStart = sentenceOffset,
                            bookId = request.bookId,
                            bookTitle = request.bookTitle,
                            origin = request.origin,
                            position = request.position,
                            manga = request.manga,
                        ),
                    )
                }
                primaryUndo = recorded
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
        CompositionLocalProvider(LocalDensity provides textDensity) { Column(modifier = Modifier.fillMaxWidth()) {
            // Top bar: Back (nested), query title, optional reread, Close. The title is left out while it would only
            // repeat the sentence below it, and the whole bar where nothing else is in it.
            val titleShown = titleAddsToSentence(currentQuery.text, request.sentence, nested = stack.size > 1)
            if (!embedded || titleShown) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stack.size > 1) {
                    IconButton(onClick = { stack.removeAt(stack.lastIndex) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
                Text(
                    text = if (titleShown) currentQuery.text else "",
                    style = MaterialTheme.typography.titleMedium.ja(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                if (!embedded && request.onRereadBubble != null && aiConfigured && container.aiSettings.isConfigured) {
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
                                    statusMessage = "Could not reread speech bubble."
                                }
                                rereading = false
                            }
                        },
                        enabled = !rereading,
                    ) {
                        Text(if (rereading) "Reading…" else "Reread")
                    }
                }
                if (!embedded) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            }

            if (!embedded || titleShown) HorizontalDivider()

            if (stack.size == 1) highlights?.let { editor ->
                editor.controls(highlightTap)?.let {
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
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = layoutMode == LayoutMode.Expanded),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (stack.size == 1 && request.sentence.isNotBlank()) {
                    item(key = "sentence_context") {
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
                                onSpeakSentence = { container.speakSentence(request.sentence) },
                            )
                        }
                    }
                }

                val res = result
                if (loading) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            MotionSpinner()
                        }
                    }
                } else if (res != null && !res.dictionariesAvailable) {
                    item(key = "no_dicts") {
                        Text(
                            text = "No dictionaries installed yet. Add a dictionary in Settings to see definitions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (groups.isEmpty()) {
                    item(key = "no_results") {
                        Text(
                            text = "No dictionary entries found for “${currentQuery.text}”.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(
                        items = groups,
                        key = { "${it.expression}\u0000${it.reading}" },
                    ) { group ->
                        val wordKey = WordRepository.key(group.expression, group.reading)
                        val isStarred = wordKey in starredKeys
                        val isLearned = wordKey in learnedKeys
                        val isIgnored = wordKey in ignoredKeys
                        val isInAnki = wordKey in inAnkiKeys
                        val isDue = wordKey in dueKeys && wordKey !in gradedKeys
                        val reviewUndo = gradedKeys[wordKey]

                        LookupGroupCard(
                            group = group,
                            showPitch = showPitch,
                            isStarred = isStarred,
                            isLearned = isLearned,
                            isIgnored = isIgnored,
                            isInAnki = isInAnki,
                            isDue = isDue,
                            reviewUndo = reviewUndo,
                            onSpeak = { container.speakWord(group.expression, group.reading) },
                            onToggleStar = {
                                scope.launch {
                                    ensureWordSaved(container, group, request, sentenceOffset)
                                    val next = !isStarred
                                    withContext(Dispatchers.IO) {
                                        container.wordRepository.setStarred(group.expression, group.reading, next)
                                    }
                                    starredKeys = if (next) starredKeys + wordKey else starredKeys - wordKey
                                }
                            },
                            onToggleLearned = {
                                scope.launch {
                                    ensureWordSaved(container, group, request, sentenceOffset)
                                    val next = !isLearned
                                    withContext(Dispatchers.IO) {
                                        if (next) {
                                            container.wordRepository.markLearned(group.expression, group.reading)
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
                                                pictureFile = tempPicture,
                                            )
                                            val outcome = container.ankiExporter.add(content)
                                            when (outcome) {
                                                is AnkiResult.Added -> {
                                                    inAnkiKeys = inAnkiKeys + wordKey
                                                    statusMessage = "Added “${group.expression}” to Anki."
                                                }
                                                AnkiResult.AlreadyInAnki -> {
                                                    inAnkiKeys = inAnkiKeys + wordKey
                                                    statusMessage = "“${group.expression}” is already in Anki."
                                                }
                                                AnkiResult.NotInstalled -> {
                                                    statusMessage = "Anki is not reachable or installed."
                                                }
                                                AnkiResult.NoPermission -> {
                                                    statusMessage = "Anki permission is required."
                                                }
                                                AnkiResult.Refused -> {
                                                    statusMessage = "Anki refused the card. Make sure your collection is open."
                                                }
                                                is AnkiResult.CustomUnusable -> {
                                                    statusMessage = "Custom note type “${outcome.name}” cannot accept this card."
                                                }
                                                is AnkiResult.Failed -> {
                                                    statusMessage = "Could not export card to Anki."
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
                    contentDescription = "Listen to sentence",
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookupGroupCard(
    group: LookupGroup,
    showPitch: Boolean,
    isStarred: Boolean,
    isLearned: Boolean,
    isIgnored: Boolean,
    isInAnki: Boolean,
    isDue: Boolean,
    reviewUndo: PanelReviewUndo?,
    onSpeak: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleLearned: () -> Unit,
    onToggleIgnored: () -> Unit,
    onAddToAnki: () -> Unit,
    onGradeDue: (Boolean) -> Unit,
    onUndoDue: (PanelReviewUndo) -> Unit,
    onLookupJapanese: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Headword + Reading + Audio
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.expression,
                        style = MaterialTheme.typography.headlineSmall.ja(),
                    )
                    if (group.reading.isNotBlank() && group.reading != group.expression) {
                        val allReadings = buildList {
                            add(group.reading)
                            addAll(group.otherReadings)
                        }.joinToString("・")
                        Text(
                            text = allReadings,
                            style = MaterialTheme.typography.bodyMedium.ja(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onSpeak) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_listen),
                        contentDescription = "Pronounce word",
                    )
                }
                IconButton(onClick = onToggleStar) {
                    if (isStarred) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Unstar",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Icon(
                            painter = painterResource(Res.drawable.ic_star_border),
                            contentDescription = "Star",
                        )
                    }
                }
                IconButton(onClick = onAddToAnki) {
                    Icon(
                        painter = painterResource(if (isInAnki) Res.drawable.ic_in_anki else Res.drawable.ic_add_card),
                        contentDescription = if (isInAnki) "In Anki" else "Add to Anki",
                        tint = if (isInAnki) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Pitch accent & frequency & inflection badges
            val visibleInflections = remember(group.inflections) {
                LookupGroups.visibleInflections(group.inflections)
            }
            if ((showPitch && group.pitches.isNotEmpty()) || group.frequencies.isNotEmpty() || visibleInflections.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (showPitch && group.pitches.isNotEmpty()) {
                        val reading = group.reading.ifEmpty { group.expression }
                        val pitchText = remember(reading, group.pitches) { formatPitchText(reading, group.pitches) }
                        if (pitchText.isNotEmpty()) {
                            AssistChip(
                                onClick = {},
                                label = { Text(pitchText, style = MaterialTheme.typography.labelSmall.ja()) },
                            )
                        }
                    }
                    group.frequencies.take(3).forEach { freq ->
                        AssistChip(
                            onClick = {},
                            label = { Text(freq.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                    if (visibleInflections.isNotEmpty()) {
                        AssistChip(
                            onClick = {},
                            label = {
                                Text(
                                    text = visibleInflections.joinToString(" ← ") { inflectionLabel(it) },
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                    }
                }
            }

            // Inline FSRS due review prompt
            if (isDue) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Due for review",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onGradeDue(false) }) { Text("Forgot") }
                            Button(onClick = { onGradeDue(true) }) { Text("Got it") }
                        }
                    }
                }
            } else if (reviewUndo != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Next review in ${reviewUndo.nextInDays}d",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(onClick = { onUndoDue(reviewUndo) }) { Text("Undo") }
                }
            }

            // Dictionary sections
            group.sections.forEachIndexed { idx, section ->
                if (idx > 0) HorizontalDivider()
                Text(
                    text = LookupGroups.shortTitle(section.dictionaryTitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                val lines = section.lines
                if (lines.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        lines.forEach { line ->
                            GlossLineRow(line = line, onLookupJapanese = onLookupJapanese)
                        }
                    }
                } else {
                    section.senses.forEachIndexed { senseIdx, sense ->
                        Text(
                            text = "${senseIdx + 1}. ${sense.glosses.joinToString("; ")}",
                            style = MaterialTheme.typography.bodyMedium.ja(),
                        )
                    }
                }
            }

            // Word status actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = onToggleLearned) {
                    if (isLearned) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Known")
                    } else {
                        Text("Mark known")
                    }
                }
                OutlinedButton(onClick = onToggleIgnored) {
                    Text(if (isIgnored) "Unignore" else "Ignore")
                }
            }
        }
    }
}

@Composable
private fun GlossLineRow(
    line: GlossLine,
    onLookupJapanese: (String) -> Unit,
) {
    val normalized = remember(line) { line.tagsLast() }
    val primaryColor = MaterialTheme.colorScheme.primary
    val variantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val tagBg = MaterialTheme.colorScheme.surfaceContainerHighest

    val textStyle = when (normalized.style) {
        GlossStyle.GLOSS -> MaterialTheme.typography.bodyMedium.ja()
        GlossStyle.EXAMPLE -> MaterialTheme.typography.bodySmall.ja()
        GlossStyle.TRANSLATION -> MaterialTheme.typography.bodySmall
        GlossStyle.NOTE -> MaterialTheme.typography.bodySmall.ja()
    }
    val textColor = when (normalized.style) {
        GlossStyle.GLOSS -> MaterialTheme.colorScheme.onSurface
        GlossStyle.EXAMPLE -> MaterialTheme.colorScheme.onSurface
        GlossStyle.TRANSLATION, GlossStyle.NOTE -> variantColor
    }

    val annotated = remember(normalized, primaryColor, tagBg) {
        buildAnnotatedString {
            val tags = normalized.items.filterIsInstance<GlossItem.Tag>()
            val nonTags = normalized.items.filterNot { it is GlossItem.Tag }

            for (item in nonTags) {
                when (item) {
                    is GlossItem.Text -> {
                        val spanStyle = SpanStyle(
                            fontWeight = if (item.bold || item.keyword) FontWeight.SemiBold else null,
                            color = if (item.keyword || item.query != null) primaryColor else androidx.compose.ui.graphics.Color.Unspecified,
                        )
                        val explicitQuery = item.query
                        if (explicitQuery != null) {
                            withLink(
                                LinkAnnotation.Clickable(
                                    tag = "q",
                                    linkInteractionListener = { onLookupJapanese(explicitQuery) },
                                ),
                            ) {
                                withStyle(spanStyle) { append(item.text) }
                            }
                        } else {
                            appendJapaneseClickable(item.text, spanStyle, onLookupJapanese)
                        }
                    }

                    is GlossItem.Ruby -> {
                        val label = if (item.reading.isNotBlank()) "${item.base}(${item.reading})" else item.base
                        val query = item.query ?: item.base
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "ruby",
                                linkInteractionListener = { onLookupJapanese(query) },
                            ),
                        ) {
                            withStyle(
                                SpanStyle(
                                    fontWeight = if (item.keyword) FontWeight.SemiBold else null,
                                    color = if (item.keyword) primaryColor else androidx.compose.ui.graphics.Color.Unspecified,
                                ),
                            ) {
                                append(label)
                            }
                        }
                    }

                    is GlossItem.Tag -> Unit
                }
            }

            if (tags.isNotEmpty()) {
                if (nonTags.isNotEmpty()) append("  ")
                withStyle(SpanStyle(background = tagBg, color = variantColor)) {
                    append(" ${GlossItem.Tag.join(tags)} ")
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (normalized.depth.coerceAtMost(4) * 10).dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (normalized.marker != null) {
            Text(
                text = normalized.marker.orEmpty(),
                style = textStyle,
                color = variantColor,
            )
        }
        Text(
            text = annotated,
            style = textStyle,
            color = textColor,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendJapaneseClickable(
    text: String,
    baseStyle: SpanStyle,
    onLookupJapanese: (String) -> Unit,
) {
    if (text.isEmpty()) return
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        val isJp = NestedLookup.isJapanese(cp)
        val start = i
        i += Character.charCount(cp)
        while (i < text.length && NestedLookup.isJapanese(text.codePointAt(i)) == isJp) {
            i += Character.charCount(text.codePointAt(i))
        }
        val segment = text.substring(start, i)
        if (isJp) {
            val scan = NestedLookup.scanText(text, start) ?: segment
            withLink(
                LinkAnnotation.Clickable(
                    tag = "jp",
                    linkInteractionListener = { onLookupJapanese(scan) },
                ),
            ) {
                withStyle(baseStyle) { append(segment) }
            }
        } else {
            withStyle(baseStyle) { append(segment) }
        }
    }
}

private suspend fun ensureWordSaved(
    container: app.honmani.reader.sharedui.platform.HonmaniContainer,
    group: LookupGroup,
    request: LookupRequest,
    sentenceOffset: Int,
) {
    withContext(Dispatchers.IO) {
        if (container.wordRepository.find(group.expression, group.reading) == null) {
            val firstGloss = group.sections.firstOrNull()?.senses?.firstOrNull()?.glosses?.joinToString("; ").orEmpty()
            container.wordRepository.record(
                LookedUpWord(
                    expression = group.expression,
                    reading = group.reading,
                    gloss = firstGloss,
                    surface = group.source,
                    sentence = request.sentence,
                    surfaceStart = sentenceOffset,
                    bookId = request.bookId,
                    bookTitle = request.bookTitle,
                    origin = request.origin,
                    position = request.position,
                    manga = request.manga,
                ),
            )
        }
    }
}

private data class LookupBadges(
    val starred: Set<String>,
    val learned: Set<String>,
    val ignored: Set<String>,
    val inAnki: Set<String>,
    val due: Set<String>,
)

private fun formatPitchText(reading: String, pitches: List<Int>): String =
    pitches.mapNotNull { downstep ->
        val pattern = PitchAccent.pattern(reading, downstep)
        if (pattern.isEmpty()) return@mapNotNull null
        buildString {
            pattern.forEach { mora ->
                append(mora.text)
                if (mora.dropsAfter) append('ꜜ')
            }
            append(" [").append(downstep).append(']')
        }
    }.joinToString(" · ")

private fun inflectionLabel(inflection: Inflection): String =
    inflection.name.lowercase().replace('_', ' ')
