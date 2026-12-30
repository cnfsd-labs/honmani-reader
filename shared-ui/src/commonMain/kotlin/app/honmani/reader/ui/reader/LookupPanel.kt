package app.honmani.reader.ui.reader

import app.honmani.reader.ui.review.PanelMeaningDialog
import app.honmani.reader.anki.firstMeaning
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.lookup.SoundEffect
import app.honmani.reader.data.difficulty.Segmenter
import app.honmani.reader.data.settings.AppearanceSettings
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.lookup_back
import app.honmani.reader.sharedui.resources.lookup_close
import app.honmani.reader.sharedui.resources.lookup_edit
import app.honmani.reader.sharedui.resources.lookup_nothing_found
import app.honmani.reader.sharedui.resources.lookup_open_dictionaries
import app.honmani.reader.sharedui.resources.lookup_panel_collapse
import app.honmani.reader.sharedui.resources.lookup_panel_expand
import app.honmani.reader.sharedui.resources.lookup_probably_name
import app.honmani.reader.sharedui.resources.lookup_probably_sound
import app.honmani.reader.ui.onboarding.noDictionariesText
import app.honmani.reader.ui.progress.OwnKanjiWords
import app.honmani.reader.ui.theme.HapticThreshold
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionSpring
import app.honmani.reader.ui.theme.motionTween
import app.honmani.reader.ui.theme.rememberHaptics
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Dictionary results for the last tap, at the bottom of the reader. The book stays tappable.
 * The panel always opens at the same height ([PanelSizing]: about half of [availableHeight]) so its
 * top edge stays put from word to word; the content scrolls inside it. Dragging the handle or
 * header up expands it (about 88%), tapping the handle toggles. Swiping down collapses and then
 * closes it: on the header row, or on the results when they are already scrolled to the top when
 * the swipe starts (so scrolling back up never closes it by accident). A new tap opens collapsed;
 * back, kanji and longer or shorter keep the state.
 */
@Composable
fun LookupPanel(
    state: LookupPanelState,
    /** The height the panel may use, e.g. the reader area; the panel sizes itself from it. */
    availableHeight: Dp,
    /** The height it opens at, in pixels, once known and when it changes. */
    onOpensAt: (Int) -> Unit = {},
    onClose: () -> Unit,
    onOpenDictionaries: () -> Unit,
    modifier: Modifier = Modifier,
    onAddToAnki: (LookupGroup) -> Unit = {},
    /** Whether words offer Add to Anki (see [app.honmani.reader.anki.AnkiSettings.isEnabled]). */
    showAnki: Boolean = true,
    /** The star of a word: star it (true) or remove the star. Words reached from a reference have no star. */
    onSetStarred: (LookupGroup, Boolean) -> Unit = { _, _ -> },
    /** "Correct furigana" in a word's overflow menu: save the corrected furigana (blank removes it); null shows no such entry. */
    onSetFurigana: ((LookupGroup, String) -> Unit)? = null,
    /** "Choose the meaning" in a word's overflow menu: keep this one for its cards; null shows no such entry. */
    onSetMeaning: ((LookupGroup, String) -> Unit)? = null,
    /** "Ignore word" in a word's overflow menu: ignore it (true) or stop ignoring it; null shows no such entry. */
    onSetIgnored: ((LookupGroup, Boolean) -> Unit)? = null,
    /** "Mark as learned" in a word's overflow menu: move it to Known; null shows no such entry. */
    onMarkLearned: ((LookupGroup) -> Unit)? = null,
    /** Opens the search screen with a text filled in, when nothing was found; null shows no such button. */
    onEditLookup: ((String) -> Unit)? = null,
    /** The listen button of a word: say it. */
    onListen: (LookupGroup) -> Unit = {},
    /** A word referenced in a definition was tapped. */
    onLookupWord: (String) -> Unit = {},
    /** A kanji of a word was tapped; see [LookupPanelState.Results.kanji]. */
    onShowKanji: (String) -> Unit = {},
    /** Back to the results before [onLookupWord] or [onShowKanji]; shown when there are some. */
    onBack: () -> Unit = {},
    /** The matched text of a tap made one character shorter. */
    onShorterMatch: () -> Unit = {},
    /** The matched text of a tap made one character longer. */
    onLongerMatch: () -> Unit = {},
    /** The sentence before the tapped one, shown dimmed above the results; blank to show none. */
    previousSentence: String = "",
    /** The read-aloud button: say the tapped sentence. */
    onReadSentence: () -> Unit = {},
    /** "Read aloud from here": the reader reads the book on from the tapped sentence; null (outside a book) offers none. */
    onReadAloudHere: (() -> Unit)? = null,
    /** "+ Learn" of a word found by a search: save it to Words; null (a tap in a book, which saves by itself) shows none. */
    onLearn: ((LookupGroup) -> Unit)? = null,
    /** Saves another result than the one the tap saved ([ReaderViewModel.saveInstead]); null: the panel saves nothing by itself. */
    onSaveInstead: ((LookupGroup) -> Unit)? = null,
    /** "Remove from Words" of a saved word found by a search, from its "In Words" label; null offers none. */
    onRemove: ((LookupGroup) -> Unit)? = null,
    /** Forgot (false) or Got it (true) for the tapped word due for review ([LookupPanelState.Results.due]); null offers none. */
    onReview: ((LookupGroup, Boolean) -> Unit)? = null,
    /** "Don't save this lookup": takes back what this tap changed (see [ReaderViewModel.dontCount]); null when it changed nothing. */
    onDontCount: (() -> Unit)? = null,
    /** The highlight swatches (a selection's lookup, or a tap on a highlighted word); null shows none. */
    highlight: HighlightControls? = null,
    /** Optional BYOK AI explanation section shown below dictionary entries on root lookups. */
    aiExplain: (@Composable () -> Unit)? = null,
    /**
     * When false, keeps the panel's Surface, header, and LazyColumn warm in the composition tree
     * without occupying space, accepting touches, or exposing semantics.
     */
    visible: Boolean = true,
) {
    // Whoever learns only starred words stars them here, so the star is one tap away.
    val picksWords by LocalHonmaniContainer.current.reviewSettings.newStarredOnly.collectAsState()
    // Moved synchronously while dragging; an earlier version queued each move as a coroutine,
    // and moves that ran after the release cancelled the closing animation, leaving the panel
    // half pushed down (it looked smaller instead of closing).
    var offset by remember { mutableFloatStateOf(0f) }
    // How far the panel is grown from its collapsed height, 0..heights.extra.
    var extra by remember { mutableFloatStateOf(0f) }
    val height = remember { floatArrayOf(0f) }
    val density = LocalDensity.current
    val appearance = rememberAppearanceSettings()
    val showPitch by (appearance?.showPitch ?: DEFAULT_SHOW_PITCH).collectAsStateWithLifecycle()
    val textPercent by (appearance?.lookupTextPercent ?: DEFAULT_TEXT_PERCENT).collectAsStateWithLifecycle()
    val lookupAnimation by (appearance?.lookupAnimation ?: DEFAULT_LOOKUP_ANIMATION).collectAsStateWithLifecycle()
    val lowPanel by LocalHonmaniContainer.current.appearanceSettings.lowPanel.collectAsStateWithLifecycle()
    val closeDistance = with(density) { CLOSE_DISTANCE.toPx() }
    val closeVelocity = with(density) { CLOSE_VELOCITY.toPx() }
    val heights = PanelSizing.heights(
        available = with(density) { availableHeight.toPx() },
        minCollapsed = with(density) { MIN_COLLAPSED.toPx() },
        roomAbove = with(density) { (BUBBLE_TOUCH_HEIGHT - BUBBLE_INSET + BUBBLE_GAP).toPx() },
        low = lowPanel,
    )
    val maxExtra = rememberUpdatedState(heights.extra)
    LaunchedEffect(heights.collapsed) { onOpensAt(heights.collapsed.roundToInt()) }
    // Changes only when a drag passes the middle, so the handle's label doesn't recompose every frame.
    val expanded by remember { derivedStateOf { extra > maxExtra.value / 2f } }
    val settleJob = remember { arrayOf<Job?>(null) }
    LaunchedEffect(heights.extra) {
        if (extra > heights.extra) extra = heights.extra
    }
    // A new tap opens collapsed; navigation inside the panel keeps the tap and so the state.
    val shownTap = remember { arrayOf(state.tap) }
    if (shownTap[0] != state.tap) {
        shownTap[0] = state.tap
        settleJob[0]?.cancel()
        settleJob[0] = null
        extra = 0f
        offset = 0f
    }
    val scope = rememberCoroutineScope()
    // The drag's settle: the usual spring, a jump in E-ink mode.
    val settleSpec = rememberUpdatedState(motionSpring<Float>(stiffness = Spring.StiffnessMedium))
    val currentOnClose = rememberUpdatedState(onClose)
    val currentTap = rememberUpdatedState(state.tap)
    val swipe = remember { SwipeState() }
    val groups = (state as? LookupPanelState.Results)?.groups
    val pageDepth = state.historyDepth()
    val rootTap = state.rootTap()
    // Back from a word looked up inside this one, everything is as it was left; every new word starts afresh.
    val places = remember(rootTap) { ArrayList<PanelPlace>() }
    val place = remember(places, groups, pageDepth) {
        places.removeAll { it.depth > pageDepth || (it.depth == pageDepth && it.groups != groups) }
        places.find { it.depth == pageDepth } ?: PanelPlace(pageDepth, groups).also(places::add)
    }
    // How much of each result is shown, by position.
    val details = place.details
    val fullMeanings by LocalHonmaniContainer.current.appearanceSettings.fullMeanings.collectAsStateWithLifecycle()
    // The best match opens with its first meanings; the others are folded to a line each until tapped.
    val detailOf = { i: Int -> details[i] ?: if (i == 0) (if (fullMeanings) Detail.FULL else Detail.BRIEF) else Detail.FOLDED }
    // The entry opened last: the panel menu's word actions act on it while it stays open.
    var lastOpened by place.lastOpened
    // The word whose furigana is being corrected.
    var correcting by remember { mutableStateOf<LookupGroup?>(null) }
    val correct = correcting
    if (correct != null && state is LookupPanelState.Results) {
        FuriganaDialog(
            expression = correct.expression,
            reading = correct.reading,
            furigana = state.furigana[WordRepository.key(correct.expression, correct.reading)].orEmpty(),
            onSave = {
                correcting = null
                onSetFurigana?.invoke(correct, it)
            },
            onDismiss = { correcting = null },
        )
    }

    // The word whose meaning is being chosen, and the meanings chosen since the panel is there.
    var choosing by remember { mutableStateOf<LookupGroup?>(null) }
    val meanings = remember { mutableStateMapOf<String, String>() }
    choosing?.let { group ->
        PanelMeaningDialog(
            expression = group.expression,
            reading = group.reading,
            first = group.firstMeaning(),
            onSave = {
                choosing = null
                meanings[WordRepository.key(group.expression, group.reading)] = it
                onSetMeaning?.invoke(group, it)
            },
            onDismiss = { choosing = null },
        )
    }

    val haptics = rememberHaptics()
    val closeThreshold = remember { HapticThreshold() }

    // Up grows the panel (after bringing it back to its place), down shrinks it, then pushes it away.
    fun dragBy(delta: Float) {
        settleJob[0]?.cancel()
        settleJob[0] = null
        if (delta < 0f) {
            val back = maxOf(delta, -offset)
            offset += back
            extra = (extra - (delta - back)).coerceAtMost(maxExtra.value)
        } else {
            val shrink = minOf(delta, extra)
            extra -= shrink
            offset += delta - shrink
        }
        val closesAt = PanelSizing.closesAt(height[0], closeDistance, CLOSE_FRACTION)
        closeThreshold.update(offset > closesAt)?.let(haptics::perform)
    }

    suspend fun settleExtra(velocity: Float) {
        val target = if (PanelSizing.settlesExpanded(extra, maxExtra.value, velocity, closeVelocity)) maxExtra.value else 0f
        animate(extra, target, initialVelocity = -velocity, animationSpec = settleSpec.value) { value, _ ->
            extra = value.coerceIn(0f, maxExtra.value)
        }
    }

    suspend fun settle(velocity: Float) {
        closeThreshold.reset()
        val tap = currentTap.value
        val job = scope.launch {
            if (offset <= 0f) {
                settleExtra(velocity)
                return@launch
            }
            val closes = offset > PanelSizing.closesAt(height[0], closeDistance, CLOSE_FRACTION) ||
                (velocity > closeVelocity && offset > 0f)
            if (closes) {
                animate(offset, maxOf(height[0], offset), initialVelocity = maxOf(velocity, 0f), animationSpec = settleSpec.value) { value, _ ->
                    offset = value
                }
                if (shownTap[0] == tap) currentOnClose.value()
            } else {
                animate(offset, 0f, initialVelocity = velocity, animationSpec = settleSpec.value) { value, _ -> offset = value }
            }
        }
        settleJob[0]?.cancel()
        settleJob[0] = job
        job.join()
    }

    val listConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Pushing back up first returns the panel to its place.
                if (available.y < 0f && offset > 0f) {
                    val used = maxOf(available.y, -offset)
                    dragBy(used)
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && source == NestedScrollSource.UserInput && swipe.startedAtTop) {
                    dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (offset <= 0f && (extra <= 0f || extra >= maxExtra.value)) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }

    // Opening: slides up briefly with a crisp fade, by a graphics layer only (no layout change,
    // so the page behind never moves). Plays when the panel becomes visible, not when the word
    // changes; skipped in E-ink mode or when "Animate lookup panel" is off.
    val motion = LocalMotionEnabled.current
    val animateOpen = motion && lookupAnimation
    val maxEnterSlidePx = with(density) { ENTER_MAX_SLIDE.toPx() }
    val entered = remember { Animatable(if (visible && !animateOpen) 1f else 0f) }
    val enterSpec = motionTween<Float>(ENTER_MS, LinearOutSlowInEasing)
    LaunchedEffect(visible, animateOpen) {
        if (!visible) {
            settleJob[0]?.cancel()
            settleJob[0] = null
            extra = 0f
            offset = 0f
            entered.snapTo(if (animateOpen) 0f else 1f)
        } else if (animateOpen) {
            entered.snapTo(0f)
            entered.animateTo(1f, enterSpec)
        } else {
            entered.snapTo(1f)
        }
    }
    val copy = rememberCopy()
    // Outside the sheet, so its rounded clip can't cut the bubble; the empty space beside it takes no touches.
    val currentVisible = rememberUpdatedState(visible)
    Column(
        modifier = modifier
            .layout { measurable, constraints ->
                if (!currentVisible.value) {
                    layout(0, 0) {}
                } else {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
            }
            .then(if (visible) Modifier else Modifier.clearAndSetSemantics {})
            .fillMaxWidth()
            .offset { IntOffset(0, offset.roundToInt()) }
            .graphicsLayer {
                val progress = if (animateOpen) entered.value else 1f
                if (progress < 1f) {
                    translationY = (1f - progress) * minOf(size.height, maxEnterSlidePx)
                    alpha = progress
                }
            },
    ) {
    selectionBubble(state)?.let { bubble ->
        SelectionBubbleRow(
            bubble = bubble,
            onShorter = onShorterMatch,
            onLonger = onLongerMatch,
            onCopy = { copy(bubble.text) },
            visible = visible,
            modifier = Modifier
                .windowInsetsPadding(
                    WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)
                        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                )
                .padding(start = 12.dp, end = 12.dp, bottom = BUBBLE_GAP - BUBBLE_INSET),
        )
    }
    val eInk = LocalEInk.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            // The height is read while measuring, not composing: a drag then only lays the panel out
            // again, frame by frame, instead of recomposing it and its results.
            .layout { measurable, constraints ->
                val target = (heights.collapsed + extra.coerceIn(0f, heights.extra)).roundToInt()
                val panelHeight = target.coerceIn(constraints.minHeight, constraints.maxHeight)
                val placeable = measurable.measure(constraints.copy(minHeight = panelHeight, maxHeight = panelHeight))
                layout(placeable.width, panelHeight) { placeable.place(0, 0) }
            }
            .onSizeChanged { height[0] = it.height.toFloat() },
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        shadowElevation = if (eInk) 0.dp else 8.dp,
    ) {
        Box(
            modifier = Modifier.windowInsetsPadding(
                WindowInsets.navigationBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            ),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // One thin row: the handle in the middle, back on the left, menu and close on the right.
                // All of it drags the panel; the tapped sentence is not repeated (it is on screen in the book).
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HEADER_HEIGHT)
                        .draggable(
                            state = rememberDraggableState { dragBy(it) },
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity -> settle(velocity) },
                        ),
                ) {
                    val handleLabel = stringResource(if (expanded) Res.string.lookup_panel_collapse else Res.string.lookup_panel_expand)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(onClickLabel = handleLabel, role = Role.Button) {
                                settleJob[0]?.cancel()
                                settleJob[0] = scope.launch {
                                    animate(extra, if (expanded) 0f else maxExtra.value, animationSpec = settleSpec.value) { value, _ ->
                                        extra = value.coerceIn(0f, maxExtra.value)
                                    }
                                }
                            }
                            .semantics { contentDescription = handleLabel },
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(width = 32.dp, height = 4.dp)
                            .background(
                                if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                CircleShape,
                            ),
                    )
                    val canGoBack = when (state) {
                        is LookupPanelState.Results -> state.previous != null
                        is LookupPanelState.Kanji -> state.previous != null
                        else -> false
                    }
                    if (canGoBack) {
                        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp)) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.lookup_back),
                            )
                        }
                    }
                    Row(modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
                        PanelMenu(
                            onReadSentence = onReadSentence.takeIf { state.tap.sentence.isNotBlank() },
                            onReadAloudHere = onReadAloudHere,
                            onDontCount = onDontCount.takeIf { state is LookupPanelState.Results && state.previous == null },
                            onCopyWord = copyableWord(state)?.let { word -> { copy(word) } },
                            onCopySentence = if (state.tap.sentence.isNotBlank()) {
                                { copy(state.tap.sentence) }
                            } else {
                                null
                            },
                            // The word actions act on the open entry (see currentEntry); a referenced word has none.
                            word = (state as? LookupPanelState.Results)?.takeIf { it.previous == null && it.groups.isNotEmpty() }?.let { results ->
                                val count = results.groups.size
                                val group = results.groups[currentEntry(count, lastOpened, detailOf)]
                                val key = WordRepository.key(group.expression, group.reading)
                                WordActions(
                                    word = menuWordLabel(group.expression, group.reading).takeIf { currentEntryAmbiguous(count, detailOf) },
                                    starred = key in results.starred,
                                    // Without Anki, or when only starred words are learned, the star stands beside the word.
                                    onSetStarred = if (showAnki && !picksWords) ({ onSetStarred(group, it) }) else null,
                                    onMarkLearned = onMarkLearned?.takeUnless { key in results.learned }?.let { { it(group) } },
                                    onCorrectFurigana = if (onSetFurigana != null && FuriganaOverride.canCorrect(group.expression)) {
                                        { correcting = group }
                                    } else {
                                        null
                                    },
                                    onChooseMeaning = if (onSetMeaning != null && group.firstMeaning().isNotEmpty()) ({ choosing = group }) else null,
                                    ignored = key in results.ignored,
                                    onSetIgnored = onSetIgnored?.let { set -> { set(group, it) } },
                                )
                            },
                        )
                        IconButton(onClick = onClose) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.lookup_close))
                        }
                    }
                }
                val highlightUnderWord = highlight?.takeIf { it.underWord && state is LookupPanelState.Results && state.previous == null && state.groups.isNotEmpty() }
                if (highlight != null && highlightUnderWord == null && (state as? LookupPanelState.Results)?.previous == null) HighlightBar(highlight)
                if (previousSentence.isNotBlank() && state is LookupPanelState.Results && state.previous == null) {
                    Text(
                        text = previousSentence,
                        style = MaterialTheme.typography.bodySmall.ja(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                    )
                }
                // Only the results scale, not the header, the bubble or the highlight bar (their height is fixed):
                // the font scale is multiplied, so dp sizes and the panel's height stay.
                val scaled = Density(density.density, density.fontScale * textPercent / 100f)
                val pageKey = state.pageKey(pageDepth)
                // Only slide horizontally when drilling into a kanji/referenced word or stepping Back within
                // the same root lookup (not on a fresh book tap or match-length step), keyed so frame 0 has no flicker.
                val lastNav = remember { mutableStateOf(Triple(rootTap, pageDepth, pageKey)) }
                val (prevTap, prevDepth, prevKey) = lastNav.value
                val pageChanged = prevKey != pageKey
                val shouldShift = motion && pageChanged && rootTap == prevTap && pageDepth != prevDepth
                val shiftDir = if (pageDepth < prevDepth) -1f else 1f
                // Reuse the LazyColumn and its subcomposition pool across taps whenever the previous
                // word stayed at the top and does not need a horizontal drill-down shift; recreate it
                // when scrolled (so a new word never shows at the old scroll offset for a frame) or
                // when shifting (so frame 0 starts at alpha 0 without flickering).
                val listStateRef = remember { arrayOfNulls<LazyListState>(1) }
                var listResetKey by remember { mutableIntStateOf(0) }
                val shownPlace = remember { arrayOf(place) }
                if (shownPlace[0] !== place) {
                    listStateRef[0]?.let {
                        shownPlace[0].index = it.firstVisibleItemIndex
                        shownPlace[0].offset = it.firstVisibleItemScrollOffset
                    }
                    shownPlace[0] = place
                }
                if (pageChanged) {
                    lastNav.value = Triple(rootTap, pageDepth, pageKey)
                    val wasScrolled = listStateRef[0]?.let {
                        it.firstVisibleItemIndex != 0 || it.firstVisibleItemScrollOffset != 0
                    } == true
                    if (wasScrolled || shouldShift || place.isScrolled) {
                        listResetKey++
                    }
                }
                val pageSpec = motionTween<Float>(PAGE_SHIFT_MS, LinearOutSlowInEasing)
                CompositionLocalProvider(LocalShowPitch provides showPitch, LocalDensity provides scaled) {
                    key(listResetKey) {
                        val listState = rememberLazyListState(place.index, place.offset)
                        listStateRef[0] = listState
                        // The same page with other results (the match made longer or shorter) also starts at the top.
                        LaunchedEffect(groups) { if (groups != null) listState.scrollToItem(place.index, place.offset) }
                        val pageTransition = remember { Animatable(if (shouldShift) 0f else 1f) }
                        val activeShiftDir = remember { shiftDir }
                        LaunchedEffect(Unit) {
                            if (pageTransition.value < 1f) pageTransition.animateTo(1f, pageSpec)
                        }
                        LaunchedEffect(pageKey) {
                            if (!shouldShift && pageTransition.value < 1f) pageTransition.snapTo(1f)
                        }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val v = pageTransition.value
                                if (v < 1f) {
                                    alpha = v
                                    translationX = (1f - v) * activeShiftDir * PAGE_SHIFT_DP.toPx()
                                }
                            },
                    ) {
                    when (state) {
                        is LookupPanelState.Results -> LazyColumn(
                            state = listState,
                            // Fills the panel below the header; a short list leaves empty space.
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        swipe.startedAtTop = !listState.canScrollBackward
                                    }
                                }
                                .nestedScroll(listConnection),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(
                                items = state.groups,
                                key = { i, group -> "$i:${group.expression}:${group.reading}" },
                                contentType = { i, _ -> if (detailOf(i) == Detail.FOLDED) 0 else 1 },
                            ) { i, group ->
                                val detail = detailOf(i)
                                if (i > 0 && (detail != Detail.FOLDED || detailOf(i - 1) != Detail.FOLDED)) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(bottom = 12.dp),
                                        color = if (eInk) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    )
                                }
                                LookupGroupItem(
                                    group = group,
                                    detail = detail,
                                    onDetail = {
                                        details[i] = it
                                        if (it != Detail.FOLDED) lastOpened = i
                                    },
                                    inAnki = WordRepository.key(group.expression, group.reading) in state.inAnki,
                                    adding = WordRepository.key(group.expression, group.reading) in state.addingToAnki,
                                    onAddToAnki = { onAddToAnki(group) },
                                    showAnki = showAnki,
                                    starred = WordRepository.key(group.expression, group.reading) in state.starred,
                                    onSetStarred = if ((!showAnki || picksWords) && state.previous == null) ({ onSetStarred(group, it) }) else null,
                                    onListen = { onListen(group) },
                                    onLookupWord = onLookupWord,
                                    onLearn = if (onLearn != null && state.previous == null) {
                                        { onLearn(group) }
                                    } else {
                                        null
                                    },
                                    onRemove = if (onRemove != null && state.previous == null) {
                                        { onRemove(group) }
                                    } else {
                                        null
                                    },
                                    saved = WordRepository.key(group.expression, group.reading) in state.saved,
                                    onSaveThis = if (onSaveInstead != null && i > 0 && state.previous == null && !state.tap.bySelection &&
                                        WordRepository.key(group.expression, group.reading) !in state.saved
                                    ) {
                                        { onSaveInstead(group) }
                                    } else {
                                        null
                                    },
                                    insteadOfSaved = state.saved.isNotEmpty(),
                                    due = onReview != null && i == 0 && state.previous == null &&
                                        state.due == WordRepository.key(group.expression, group.reading),
                                    onReview = { gotIt -> onReview?.invoke(group, gotIt) },
                                    kanji = state.kanji,
                                    onShowKanji = onShowKanji,
                                    furigana = state.furigana[WordRepository.key(group.expression, group.reading)].orEmpty(),
                                    cardMeaning = meanings[WordRepository.key(group.expression, group.reading)],
                                    metIn = state.tap.sentence.takeIf { i == 0 && state.previous == null },
                                    underMeanings = highlightUnderWord?.takeIf { i == 0 }?.let { { HighlightBar(it, inset = 0.dp) } },
                                )
                            }
                            if (aiExplain != null && state.previous == null) {
                                item(key = "ai-explain") {
                                    aiExplain()
                                }
                            }
                        }
                        is LookupPanelState.Kanji -> {
                            val kanjiScroll = rememberScrollState()
                            LaunchedEffect(state.kanji) { kanjiScroll.scrollTo(0) }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(kanjiScroll) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                            swipe.startedAtTop = !kanjiScroll.canScrollBackward
                                        }
                                    }
                                    .nestedScroll(listConnection)
                                    .verticalScroll(kanjiScroll)
                                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                            ) {
                                KanjiCard(state.kanji)
                                OwnKanjiWords(state.kanji.character, onLookupWord, Modifier.padding(top = 16.dp))
                            }
                        }
                        is LookupPanelState.NothingFound -> Column(modifier = Modifier.fillMaxSize()) {
                            if (showsNothingFound(state.tap, highlightBar = highlight != null)) {
                                Message(
                                    nothingFoundMessage(state.tap.text, nothingFoundText(state.tap.text)),
                                    bottomPadding = 0.dp,
                                )
                            }
                            if (onEditLookup != null) {
                                TextButton(onClick = { onEditLookup(editLookupText(state.tap.text)) }, modifier = Modifier.padding(start = 8.dp)) {
                                    Text(stringResource(Res.string.lookup_edit))
                                }
                            }
                        }
                        is LookupPanelState.NoDictionaries -> Column(modifier = Modifier.fillMaxSize().padding(bottom = 8.dp)) {
                            Message(noDictionariesText())
                            TextButton(onClick = onOpenDictionaries, modifier = Modifier.padding(start = 8.dp)) {
                                Text(stringResource(Res.string.lookup_open_dictionaries))
                            }
                        }
                    }
                    }
                    }
                }
            }
        }
    }
    }
}

/** Whether words draw their pitch accent (Settings → Reading); results in a panel read it here. */
internal val LocalShowPitch = compositionLocalOf { true }

private val DEFAULT_SHOW_PITCH = MutableStateFlow(true)
private val DEFAULT_LOOKUP_ANIMATION = MutableStateFlow(true)
private const val PAGE_SHIFT_MS = 120
private val PAGE_SHIFT_DP = 16.dp

private fun LookupPanelState.historyDepth(): Int {
    var depth = 0
    var cur: LookupPanelState? = this
    while (cur != null) {
        cur = when (cur) {
            is LookupPanelState.Results -> cur.previous
            is LookupPanelState.Kanji -> cur.previous
            else -> null
        }
        if (cur != null) depth++
    }
    return depth
}

private fun LookupPanelState.rootTap(): TapLookup? {
    var cur: LookupPanelState? = this
    while (true) {
        val prev = when (cur) {
            is LookupPanelState.Results -> cur.previous
            is LookupPanelState.Kanji -> cur.previous
            else -> null
        }
        if (prev == null) return cur?.tap
        cur = prev
    }
}

private fun LookupPanelState.pageKey(depth: Int): String = when (this) {
    is LookupPanelState.Results -> "r:$depth:${tap.text}:${groups.firstOrNull()?.expression.orEmpty()}"
    is LookupPanelState.Kanji -> "k:$depth:${kanji.character}"
    is LookupPanelState.NothingFound -> "n:${tap.text}"
    is LookupPanelState.NoDictionaries -> "d"
}

private val DEFAULT_TEXT_PERCENT = MutableStateFlow(AppearanceSettings.LOOKUP_TEXT_DEFAULT)

/** The app's appearance settings, or null where there is no app (a preview). */
@Composable
private fun rememberAppearanceSettings(): AppearanceSettings? = LocalHonmaniContainer.current.appearanceSettings

private const val MAX_SHOWN_TEXT = 8

/**
 * Whether a lookup that found nothing says "No entry for": not for text selected with a long
 * press (a passage, often several words) when the panel offers to highlight it ([highlightBar]):
 * the highlight actions are what the panel is for then.
 */
fun showsNothingFound(tap: TapLookup, highlightBar: Boolean): Boolean = !(tap.bySelection && highlightBar)

/** What the panel says when nothing was found for [text]; [shown]: the part of it to name. A run of katakana is probably a sound or a name. */
@Composable
fun nothingFoundMessage(text: String, shown: String): String =
    katakanaName(text)?.let { stringResource(if (SoundEffect.repeats(it)) Res.string.lookup_probably_sound else Res.string.lookup_probably_name, it) } ?: stringResource(Res.string.lookup_nothing_found, shown)

/** The run of at least two katakana that [text] starts with (トム in トムは), also across a ・ (ジョン・スミス); null: none. */
fun katakanaName(text: String): String? =
    text.takeWhile { Segmenter.isKatakana(it) || it == '・' }.trimEnd('・').takeIf { it.length >= 2 && it.first() != 'ー' }

/** The start of the tapped text for "No entry for": up to [MAX_SHOWN_TEXT] characters, cut before the first punctuation mark or space. */
fun nothingFoundText(text: String): String {
    val head = text.take(MAX_SHOWN_TEXT)
    val end = head.indexOfFirst { it.isWhitespace() || Character.getType(it) in PUNCTUATION_TYPES }
    return if (end > 0) head.substring(0, end) else head
}

private val PUNCTUATION_TYPES = setOf(
    Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
    Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION,
).map { it.toInt() }.toSet()

/**
 * Trims a tap's 20-character slice for "Edit and look up" before the first sentence or clause
 * boundary, line break, space, or bracket so trailing text does not fill the field (mid-word
 * punctuation such as ・ stays intact).
 */
fun editLookupText(text: String): String {
    val trimmed = text.trim()
    for (i in 1 until trimmed.length) {
        val ch = trimmed[i]
        if (ch.isWhitespace() || ch in EDIT_LOOKUP_STOPS) return trimmed.substring(0, i)
    }
    return trimmed
}

private const val EDIT_LOOKUP_STOPS = "。、！？!?.,;:；：…‥「」『』（）()【】《》〈〉〔〕［］[]{}”“‘’\""

/** The header row: the height of its buttons, for the thumb at the bottom of a tall phone. */
private val HEADER_HEIGHT = 48.dp

/** In a short (landscape) area the collapsed panel is at least this tall, up to 60% of the area. */
private val MIN_COLLAPSED = 220.dp

private val CLOSE_DISTANCE = 56.dp
private val CLOSE_VELOCITY = 600.dp

/** Pushed down by this share of its height, the panel closes on release. */
private const val CLOSE_FRACTION = 0.25f

private const val ENTER_MS = 130
private val ENTER_MAX_SLIDE = 96.dp

/** What was open of a word's [groups], and how far they were scrolled, while another word is looked up from there. */
private class PanelPlace(val depth: Int, val groups: List<LookupGroup>?) {
    val details = mutableStateMapOf<Int, Detail>()
    val lastOpened = mutableStateOf<Int?>(null)
    var index = 0
    var offset = 0
    val isScrolled: Boolean get() = index != 0 || offset != 0
}

/** Whether the current touch on the results began with them scrolled to the top. */
private class SwipeState {
    var startedAtTop = false
}

@Composable
private fun Message(text: String, bottomPadding: Dp = 16.dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = bottomPadding),
    )
}
