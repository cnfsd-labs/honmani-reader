package app.honmani.reader.ui.review

import app.honmani.reader.sharedui.resources.review_done_remembered_today
import app.honmani.reader.ui.reader.PanelUndo
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.review.ReviewSentences
import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.lookup.Furigana
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.manga.MangaPictureEditor
import app.honmani.reader.sharedui.manga.MangaPictureView
import app.honmani.reader.sharedui.manga.MangaPictures
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.decodePictureWithin
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.review_left_due
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_lookup_word
import app.honmani.reader.sharedui.resources.action_more_options
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.furigana_correct
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.ic_stop
import app.honmani.reader.sharedui.resources.picture_change
import app.honmani.reader.sharedui.resources.review_add_note
import app.honmani.reader.sharedui.resources.review_ask_on
import app.honmani.reader.sharedui.resources.review_bury
import app.honmani.reader.sharedui.resources.review_card_back
import app.honmani.reader.sharedui.resources.review_card_back_note
import app.honmani.reader.sharedui.resources.review_card_front
import app.honmani.reader.sharedui.resources.review_close
import app.honmani.reader.sharedui.resources.review_continue_reading
import app.honmani.reader.sharedui.resources.review_done_again
import app.honmani.reader.sharedui.resources.review_done_close
import app.honmani.reader.sharedui.resources.review_done_counts
import app.honmani.reader.sharedui.resources.review_done_empty
import app.honmani.reader.sharedui.resources.review_done_held_back
import app.honmani.reader.sharedui.resources.review_done_known_words
import app.honmani.reader.sharedui.resources.review_done_known_words_more
import app.honmani.reader.sharedui.resources.review_done_limit_reached
import app.honmani.reader.sharedui.resources.review_done_missed
import app.honmani.reader.sharedui.resources.review_done_missed_more
import app.honmani.reader.sharedui.resources.review_done_now_known
import app.honmani.reader.sharedui.resources.review_done_remembered
import app.honmani.reader.sharedui.resources.review_done_still_today
import app.honmani.reader.sharedui.resources.review_done_time
import app.honmani.reader.sharedui.resources.review_done_title
import app.honmani.reader.sharedui.resources.review_done_tomorrow
import app.honmani.reader.sharedui.resources.review_edit_label
import app.honmani.reader.sharedui.resources.review_edit_meaning
import app.honmani.reader.sharedui.resources.review_edit_note
import app.honmani.reader.sharedui.resources.review_edit_sentence
import app.honmani.reader.sharedui.resources.review_edit_title
import app.honmani.reader.sharedui.resources.review_first_question
import app.honmani.reader.sharedui.resources.review_forgot
import app.honmani.reader.sharedui.resources.review_from_book
import app.honmani.reader.sharedui.resources.review_go_on_today
import app.honmani.reader.sharedui.resources.review_got_it
import app.honmani.reader.sharedui.resources.review_left_again
import app.honmani.reader.sharedui.resources.review_left_new
import app.honmani.reader.sharedui.resources.review_mark_known
import app.honmani.reader.sharedui.resources.review_mark_known_note
import app.honmani.reader.sharedui.resources.review_more
import app.honmani.reader.sharedui.resources.review_new_label
import app.honmani.reader.sharedui.resources.review_next_at_once
import app.honmani.reader.sharedui.resources.review_next_forgot
import app.honmani.reader.sharedui.resources.review_next_got_it
import app.honmani.reader.sharedui.resources.review_next_once_more
import app.honmani.reader.sharedui.resources.review_no_meaning
import app.honmani.reader.sharedui.resources.review_not_a_word
import app.honmani.reader.sharedui.resources.review_not_a_word_note
import app.honmani.reader.sharedui.resources.review_note_label
import app.honmani.reader.sharedui.resources.review_note_title
import app.honmani.reader.sharedui.resources.review_now
import app.honmani.reader.sharedui.resources.review_often_forgotten
import app.honmani.reader.sharedui.resources.review_often_forgotten_noted
import app.honmani.reader.sharedui.resources.review_open_in_book
import app.honmani.reader.sharedui.resources.review_open_in_manga
import app.honmani.reader.sharedui.resources.review_remove
import app.honmani.reader.sharedui.resources.review_remove_note
import app.honmani.reader.sharedui.resources.review_second_label
import app.honmani.reader.sharedui.resources.review_sentence_label
import app.honmani.reader.sharedui.resources.review_sentence_note
import app.honmani.reader.sharedui.resources.review_sentence_title
import app.honmani.reader.sharedui.resources.review_sentence_without
import app.honmani.reader.sharedui.resources.review_shortcuts_hint
import app.honmani.reader.sharedui.resources.review_show_answer
import app.honmani.reader.sharedui.resources.review_speak_sentence
import app.honmani.reader.sharedui.resources.review_speak_word
import app.honmani.reader.sharedui.resources.review_speaker_sentence
import app.honmani.reader.sharedui.resources.review_speaker_stop
import app.honmani.reader.sharedui.resources.review_speaker_word
import app.honmani.reader.sharedui.resources.review_start_over
import app.honmani.reader.sharedui.resources.review_start_over_note
import app.honmani.reader.sharedui.resources.review_stop_audio
import app.honmani.reader.sharedui.resources.review_suspend
import app.honmani.reader.sharedui.resources.review_suspend_note
import app.honmani.reader.sharedui.resources.review_swipe_hint
import app.honmani.reader.sharedui.resources.review_title
import app.honmani.reader.sharedui.resources.word_history
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.SwipeableSnackbarHost
import app.honmani.reader.ui.anki.rememberAnkiEnabled
import app.honmani.reader.ui.anki.rememberCardAccess
import app.honmani.reader.ui.anki.showAnkiResult
import app.honmani.reader.ui.anki.showVoiceProblem
import app.honmani.reader.ui.keepTaps
import app.honmani.reader.ui.lookup.lookupAt
import app.honmani.reader.ui.reader.FuriganaDialog
import app.honmani.reader.ui.reader.Headword
import app.honmani.reader.ui.reader.LookupPanel
import app.honmani.reader.ui.reader.PitchReading
import app.honmani.reader.ui.reader.ReaderViewModel
import app.honmani.reader.ui.reader.rememberPitch
import app.honmani.reader.ui.stats.duration as statsDuration
import app.honmani.reader.ui.theme.CollectHaptics
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.HapticThreshold
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.gotItColors
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionBounce
import app.honmani.reader.ui.theme.motionSpring
import app.honmani.reader.ui.theme.motionTween
import app.honmani.reader.ui.theme.rememberHaptics
import app.honmani.reader.ui.words.OpenablePlaces
import java.io.File
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The review: one card at a time. Tap to show the answer, then Forgot or Got it (or swipe left
 * or right). Every answer is saved at once, so Back keeps what was done.
 */
@Composable
fun ReviewScreen(
    onClose: () -> Unit,
    /** Opens the book (by its library id) a card's sentence came from, at the sentence's place (ttu's character count) if known. */
    onOpenBook: (bookId: Long, position: Long?) -> Unit,
    /** The manga there are to open a card's sentence in, and how. */
    openable: OpenablePlaces = OpenablePlaces(),
    onOpenManga: (MangaPlace) -> Unit = {},
    /** The place of a card is about to be opened: whoever comes back within [ReviewViewModel.WAIT_FOR_BOOK_MS] finds the card again. */
    onWait: () -> Unit = {},
    /** Opens Settings → Dictionaries from the lookup panel when no dictionaries are installed. */
    onOpenDictionaries: () -> Unit = {},
    /** The book read last, offered when the session is done; null: only Close. */
    continueBook: ReadNext.Continue? = null,
    viewModel: ReviewViewModel = viewModel(factory = ReviewViewModel.factory(LocalHonmaniContainer.current)),
    // Its own lookup panel: a look-up on a card saves no word and counts as no lapse.
    panelModel: ReaderViewModel = viewModel(key = "review", factory = ReaderViewModel.reviewFactory(LocalHonmaniContainer.current)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = LocalPlatformActions.current
    val messages = rememberMessages()
    val snackbar = remember { SnackbarHostState() }
    val anki = rememberCardAccess()
    val ankiEnabled = rememberAnkiEnabled()
    LaunchedEffect(viewModel) { viewModel.startIfNeeded() }
    // A card answered with motion on leaves as a ghost while the next one is already shown; the answer
    // itself is recorded at once, so a tap during the animation works.
    val motionOn = LocalMotionEnabled.current
    var leaving by remember { mutableStateOf<Leaving?>(null) }
    // How far the shown card is scrolled: it leaves as it was read.
    var cardScrolled by remember { mutableIntStateOf(0) }
    val undo: (Long?) -> Unit = { action ->
        leaving = null
        viewModel.undo(action)
    }
    // The action the snackbar on screen names; a newer action (or an undo) closes it.
    var noticeAction by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.notices.collect { notice ->
            noticeAction = notice.action
            val result = snackbar.showSnackbar(
                message = textOf(notice.message, notice.word),
                actionLabel = if (notice.undoable) textOf(Res.string.action_undo) else null,
                duration = SnackbarDuration.Short,
            )
            noticeAction = null
            if (result == SnackbarResult.ActionPerformed) undo(notice.action)
        }
    }
    LaunchedEffect(state.lastAction, noticeAction) {
        if (noticeAction != null && noticeAction != state.lastAction) snackbar.currentSnackbarData?.dismiss()
    }
    // Predefined haptic effects follow the system's touch-feedback setting; the sounds are off by default.
    val haptics = rememberHaptics()
    val uiSounds = LocalHonmaniContainer.current.uiSounds
    val container = LocalHonmaniContainer.current
    val showPictures by container.reviewSettings.mangaPicture.collectAsStateWithLifecycle()
    val pictures = container.mangaPictures.takeIf { showPictures }
    LaunchedEffect(viewModel) {
        viewModel.cues.collect { cue ->
            // Swiped answers already ticked when crossing the commit threshold; avoid a double buzz on release.
            if (!cue.swiped || cue.finished) {
                haptics.perform(if (cue.gotIt || cue.finished) Haptic.Confirm else Haptic.Reject)
            }
            uiSounds.play(
                when {
                    cue.finished -> UiSound.SESSION_DONE
                    cue.gotIt -> UiSound.GOT_IT
                    else -> UiSound.FORGOT
                },
            )
            // The session is done: the home-screen widget's due count goes down.
            if (cue.finished) actions.refreshWidget()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.voiceProblems.collect { showVoiceProblem(messages, it) }
    }
    // Sound ends with the screen: leaving the app or the review, never over the next thing.
    // A rotation recreates the activity but not the screen's state: the sound plays on.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
                val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !actions.isRecreating) viewModel.stopAudio("background")
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!actions.isRecreating) viewModel.endSession()
        }
    }
    LaunchedEffect(panelModel) {
        panelModel.ankiResults.collect { (expression, result) -> showAnkiResult(messages, expression, result) }
    }
    PanelUndo(panelModel, snackbar)
    CollectHaptics(panelModel.haptics)
    // The splitter for a tap inside a word (末っ子 for one on っ): loaded once the first answer shows.
    val answerShown = state.revealed && state.card != null
    LaunchedEffect(answerShown) { if (answerShown) container.wordMarker.prepare() }
    LaunchedEffect(panelModel) {
        panelModel.voiceProblems.collect { showVoiceProblem(messages, it) }
    }
    PlatformBackHandler(onBack = onClose)

    val answer: (Boolean, Float) -> Unit = { gotIt, from ->
        val shown = state.card
        if (motionOn && shown != null && (state.revealed || state.swipeBeforeReveal)) {
            leaving = Leaving(shown, state.revealed, state.showSentence, cardKey(state), gotIt, from, cardScrolled)
        }
        if (from != 0f) viewModel.swiped()
        if (gotIt) viewModel.gotIt(swiped = from != 0f) else viewModel.forgot(swiped = from != 0f)
    }

    val panel by panelModel.panel.collectAsStateWithLifecycle()
    val highlight by panelModel.highlight.collectAsStateWithLifecycle()
    // Where the sentence was tapped for the panel now open; null while none is, or for the card's own word.
    var tappedAt by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(panel == null) { if (panel == null) tappedAt = null }
    // The tapped line stays in sight: the card moves up when the panel would cover it.
    var tappedBottom by remember { mutableFloatStateOf(0f) }
    var panelTop by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    val lineGap = with(LocalDensity.current) { LINE_ABOVE_PANEL.toPx() }
    val lift by animateFloatAsState(
        if (panel != null && tappedAt != null) (tappedBottom + lineGap - panelTop).coerceAtLeast(0f) else 0f,
        motionTween(REVEAL_MS),
        label = "lift",
    )
    val lookUpWord = { card: ReviewCardUi ->
        tappedAt = null
        panelModel.showSearched(card.expression, card.reading)
    }
    val lookUpAt = { at: Int ->
        state.card?.sentence?.text?.let { sentence ->
            tappedAt = at
            panelModel.onTap(lookupAt(sentence, at))
        }
        Unit
    }
    // Finds the sentence's character under a point of the screen, for a tap beside the open panel.
    var sentenceAt by remember { mutableStateOf<((Offset) -> Int?)?>(null) }
    // The keys of a computer. A button that had the focus is gone with its card, so the focus comes back for each one.
    val keyFocus = remember { FocusRequester() }
    if (actions.isDesktop) LaunchedEffect(cardKey(state), state.revealed, panel == null) { if (panel == null) keyFocus.requestFocus() }
    val onKey: (KeyEvent) -> Boolean = { event ->
        val key = if (event.type == KeyEventType.KeyDown && panel == null && state.card != null) reviewKey(event, state.revealed) else null
        when (key) {
            ReviewKey.SHOW -> viewModel.reveal()
            ReviewKey.FORGOT -> answer(false, 0f)
            ReviewKey.GOT_IT -> answer(true, 0f)
            ReviewKey.SPEAK -> viewModel.speakWord()
            null -> Unit
        }
        key != null
    }

    Surface(modifier = Modifier.fillMaxSize().focusRequester(keyFocus).focusable(enabled = actions.isDesktop).onPreviewKeyEvent(onKey)) {
        var editingNote by rememberSaveable { mutableStateOf(false) }
        Scaffold(
            topBar = {
                ReviewTopBar(
                    state = state,
                    viewModel = viewModel,
                    onUndo = { undo(null) },
                    onClose = onClose,
                    onLookUp = lookUpWord,
                    onOpenBook = { id, position ->
                        viewModel.waitForBook()
                        onWait()
                        onOpenBook(id, position)
                    },
                    openable = openable,
                    onOpenManga = { place ->
                        viewModel.waitForBook()
                        onWait()
                        onOpenManga(place)
                    },
                    editingNote = editingNote,
                    onEditNote = { editingNote = it },
                )
            },
            // The answer buttons sit in the bottom bar so a snackbar shows above them, never over them.
            // Kept while the last card's leaving ghost is still flying off so the card height doesn't jump.
            bottomBar = {
                if (state.card != null || leaving != null) {
                    val bottomBarResize = motionTween<androidx.compose.ui.unit.IntSize>(REVEAL_MS)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentWidth()
                            // Its padding is inside, the card's outside.
                            .widthIn(max = CARD_MAX_WIDTH + 32.dp)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .graphicsLayer { alpha = if (state.card == null) 0f else 1f }
                            .then(if (motionOn) Modifier.animateContentSize(bottomBarResize) else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val card = state.card ?: leaving?.card
                        if (state.speakers && card != null) {
                            // Hearing the word gives its reading away.
                            if (state.revealed || state.card == null || state.listenFirst) Speakers(
                                withSentence = (state.showSentence || state.revealed) && card.sentence != null,
                                speaking = state.speaking,
                                onWord = viewModel::speakWord,
                                onSentence = viewModel::speakSentence,
                            )
                        }
                        AnswerButtons(
                            revealed = state.revealed || state.card == null,
                            nextDays = state.card?.nextDays,
                            asksAgain = state.card?.asksAgain == true,
                            last = state.remaining <= 1,
                            swipeHint = state.swipeHint && state.card != null,
                            onReveal = viewModel::reveal,
                            onForgot = { answer(false, 0f) },
                            onGotIt = { answer(true, 0f) },
                        )
                        if (actions.isDesktop) {
                            Text(
                                stringResource(Res.string.review_shortcuts_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            },
            snackbarHost = { SwipeableSnackbarHost(snackbar) },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val card = state.card
                // Shared container so the last card's exit animation plays cleanly over Finished and clears leaving.
                Box(Modifier.weight(1f).widthIn(max = CARD_MAX_WIDTH).fillMaxWidth()) {
                    if (card != null) {
                        val shownKey = cardKey(state)
                        // A fresh state per card; the one after an answered card comes in with a small scale and fade.
                        key(shownKey) {
                            val entering = remember { leaving != null }
                            if (leaving?.key != shownKey) {
                                CardFace(
                                    card = card,
                                    revealed = state.revealed,
                                    showSentence = state.showSentence,
                                    pictures = pictures,
                                    swipeBeforeReveal = state.swipeBeforeReveal,
                                    entering = entering,
                                    onReveal = viewModel::reveal,
                                    onAnswer = answer,
                                    onScrolled = { cardScrolled = it },
                                    lookedUp = tappedAt?.let { at -> highlight?.takeIf { panel != null }?.let { (at - it.back) until (at - it.back + it.length) } },
                                    // Where the line stands without the card's own way up.
                                    onTapped = { tappedBottom = it + lift },
                                    onLookUp = { at -> if (at == null || card.sentence == null) lookUpWord(card) else lookUpAt(at) },
                                    onSentencePlaced = { sentenceAt = it },
                                    onAddNote = { editingNote = true },
                                    onSuspend = viewModel::suspend,
                                    modifier = Modifier.fillMaxSize().graphicsLayer { translationY = -lift },
                                )
                            }
                        }
                    } else if (!state.loading) {
                        // Wait for the last card's exit animation to clear before starting the Finished pop.
                        if (leaving == null) {
                            Finished(state, onClose, continueBook, { onOpenBook(it, null) }, viewModel::reviewMore, viewModel::reviewToday, modifier = Modifier.fillMaxSize())
                        }
                    } else {
                        LoadingSpinner(Modifier.fillMaxSize())
                    }
                    leaving?.let { gone ->
                        key(gone) {
                            CardFace(
                                card = gone.card,
                                revealed = gone.revealed,
                                showSentence = gone.showSentence,
                                pictures = pictures,
                                leave = gone,
                                onLeft = { if (leaving === gone) leaving = null },
                                onReveal = {},
                                onAnswer = { _, _ -> },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }

    val shown = panel
    if (shown != null) {
        var scrim by remember { mutableStateOf<LayoutCoordinates?>(null) }
        PlatformBackHandler { if (!panelModel.back()) panelModel.dismiss() }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = SCRIM_ALPHA))
                // Another word of the sentence is looked up right away; anywhere else closes the panel.
                .onGloballyPositioned { scrim = it }
                .pointerInput(panelModel) {
                    detectTapGestures { tap ->
                        val at = scrim?.takeIf { it.isAttached }?.let { sentenceAt?.invoke(it.localToRoot(tap)) }
                        if (at != null) lookUpAt(at) else panelModel.dismiss()
                    }
                },
        ) {
            LookupPanel(
                state = shown,
                availableHeight = maxHeight,
                onClose = panelModel::dismiss,
                onOpenDictionaries = {
                    panelModel.dismiss()
                    onOpenDictionaries()
                },
                onAddToAnki = { group -> anki.whenReady { panelModel.addToAnki(group) } },
                showAnki = ankiEnabled,
                onSetStarred = panelModel::setStarred,
                onListen = panelModel::listen,
                onLearn = panelModel::learn,
                onShorterMatch = { panelModel.changeMatch(longer = false) },
                onLongerMatch = { panelModel.changeMatch(longer = true) },
                onLookupWord = panelModel::lookupWord,
                onShowKanji = panelModel::showKanji,
                onBack = { panelModel.back() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onGloballyPositioned { panelTop = it.positionInRoot().y }
                    .keepTaps(),
            )
        }
    }
}

/** Forgotten so many times, a word is only ground down by more reviews: the card offers other ways. */
private const val OFTEN_FORGOTTEN = 8

@Composable
private fun ReviewTopBar(
    state: ReviewUiState,
    viewModel: ReviewViewModel,
    onUndo: () -> Unit,
    onClose: () -> Unit,
    onLookUp: (ReviewCardUi) -> Unit,
    onOpenBook: (Long, Long?) -> Unit,
    openable: OpenablePlaces,
    onOpenManga: (MangaPlace) -> Unit,
    editingNote: Boolean,
    onEditNote: (Boolean) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var showingHistory by rememberSaveable { mutableStateOf(false) }
    var editingSentence by rememberSaveable { mutableStateOf(false) }
    var choosingDay by rememberSaveable { mutableStateOf(false) }
    var editingPicture by rememberSaveable { mutableStateOf(false) }
    val showsPictures by LocalHonmaniContainer.current.reviewSettings.mangaPicture.collectAsStateWithLifecycle()
    var editingFurigana by rememberSaveable { mutableStateOf(false) }
    val card = state.card
    Surface(color = MaterialTheme.colorScheme.surface) {
      Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.review_close))
            }
            Text(
                text = when {
                    card == null -> stringResource(Res.string.review_title)
                    // No total: it stands still while new words are asked once more.
                    else -> listOfNotNull(
                        state.remainingDue.takeIf { it > 0 }?.let { stringResource(Res.string.review_left_due, it) },
                        state.remainingNew.takeIf { it > 0 }?.let { stringResource(Res.string.review_left_new, it) },
                        state.remainingAgain.takeIf { it > 0 }?.let { stringResource(Res.string.review_left_again, it) },
                    ).joinToString(" · ")
                },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = MaterialTheme.typography.titleMedium.fontSize),
                modifier = Modifier.weight(1f),
            )
            // Only once there is something to take back.
            if (state.canUndo) {
                TextButton(onClick = onUndo) {
                    Text(stringResource(Res.string.action_undo))
                }
            }
            if (card != null) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.action_more_options))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        val close = { menuOpen = false }
                        MenuItem(Res.string.review_now, close, action = viewModel::reviewNow)
                        MenuItem(Res.string.review_bury, close, action = viewModel::bury)
                        MenuItem(Res.string.review_ask_on, close) { choosingDay = true }
                        if (!card.isNew) MenuItem(Res.string.review_start_over, close, Res.string.review_start_over_note, action = viewModel::startOver)
                        MenuItem(Res.string.review_mark_known, close, Res.string.review_mark_known_note, action = viewModel::markKnown)
                        MenuItem(Res.string.review_suspend, close, Res.string.review_suspend_note, action = viewModel::suspend)
                        HorizontalDivider()
                        MenuItem(Res.string.review_edit_meaning, close) { editing = true }
                        if (card.sentenceIsOwn) MenuItem(Res.string.review_edit_sentence, close) { editingSentence = true }
                        if (card.sentence?.manga != null && showsPictures) MenuItem(Res.string.picture_change, close) { editingPicture = true }
                        MenuItem(if (card.note.isEmpty()) Res.string.review_add_note else Res.string.review_edit_note, close) { onEditNote(true) }
                        if (FuriganaOverride.canCorrect(card.expression)) {
                            MenuItem(Res.string.furigana_correct, close) { editingFurigana = true }
                        }
                        HorizontalDivider()
                        MenuItem(Res.string.word_history, close) { showingHistory = true }
                        MenuItem(Res.string.action_lookup_word, close) { onLookUp(card) }
                        val sentence = card.sentence
                        val bookId = sentence?.bookId
                        if (bookId != null) MenuItem(Res.string.review_open_in_book, close) { onOpenBook(bookId, sentence.position) }
                        val manga = sentence?.manga?.takeIf(openable::has)
                        if (manga != null) MenuItem(Res.string.review_open_in_manga, close) { onOpenManga(manga) }
                        HorizontalDivider()
                        MenuItem(Res.string.review_not_a_word, close, Res.string.review_not_a_word_note, action = viewModel::ignore)
                        MenuItem(Res.string.review_remove, close, Res.string.review_remove_note, danger = true, action = viewModel::remove)
                    }
                }
            }
        }
        // How far the session is: it fills as cards are answered (a Forgot adds its card again),
        // and stays full on the finished screen so the bar doesn't jump away.
        if (card != null || state.done > 0) {
            ProgressBar(
                progress = { state.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
        }
      }
    }
    if (editingPicture) card?.sentence?.let { MangaPictureEditor(it) { editingPicture = false } }
    if (choosingDay && card != null) {
        AskOnDialog(
            onPick = {
                choosingDay = false
                viewModel.askOn(it)
            },
            onDismiss = { choosingDay = false },
        )
    }
    if (editing && card != null) {
        MeaningDialog(
            expression = card.expression,
            reading = card.reading,
            meaning = card.gloss,
            onSave = {
                editing = false
                viewModel.editMeaning(it)
            },
            onDismiss = { editing = false },
        )
    }
    if (editingFurigana && card != null) {
        FuriganaDialog(
            expression = card.expression,
            reading = card.reading,
            furigana = card.furigana,
            onSave = {
                editingFurigana = false
                viewModel.editFurigana(it)
            },
            onDismiss = { editingFurigana = false },
        )
    }
    val editable = card?.sentence?.takeIf { card.sentenceIsOwn }
    if (editingSentence && card != null && editable != null) {
        SentenceDialog(
            expression = card.expression,
            sentence = editable,
            onSave = {
                editingSentence = false
                viewModel.editSentence(editable, it)
            },
            onDismiss = { editingSentence = false },
        )
    }
    if (editingNote && card != null) {
        NoteDialog(
            expression = card.expression,
            note = card.note,
            onSave = {
                onEditNote(false)
                viewModel.editNote(it)
            },
            onDismiss = { onEditNote(false) },
        )
    }
    if (showingHistory && card != null) WordHistorySheet(card.wordId, card.expression, onDismiss = { showingHistory = false })
}

@Composable
internal fun MenuItem(label: StringResource, close: () -> Unit, note: StringResource? = null, danger: Boolean = false, action: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(label), color = if (danger) MaterialTheme.colorScheme.error else Color.Unspecified)
                if (note != null) Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        onClick = {
            close()
            action()
        },
    )
}

/** The text fades out at an edge behind which more of it is; nothing on e-ink, where a fade is a smudge. */
@Composable
private fun Modifier.fadingEdges(scroll: ScrollState): Modifier {
    if (LocalEInk.current) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val edge = 28.dp.toPx()
        val above = (scroll.value / edge).coerceIn(0f, 1f)
        val below = ((scroll.maxValue - scroll.value) / edge).coerceIn(0f, 1f)
        if (above > 0f) {
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 1f - above), Color.Black), endY = edge), size = size.copy(height = edge), blendMode = BlendMode.DstIn)
        }
        if (below > 0f) {
            val top = size.height - edge
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - below)), startY = top, endY = size.height),
                topLeft = Offset(0f, top), size = size.copy(height = edge), blendMode = BlendMode.DstIn,
            )
        }
    }
}

/** The card: the front, and below it the back once shown. Swiping it (after the answer is shown) grades it. */
@Composable
private fun CardFace(
    card: ReviewCardUi,
    revealed: Boolean,
    showSentence: Boolean,
    /** Where a card's manga picture comes from; null: cards show none. */
    pictures: MangaPictures?,
    onReveal: () -> Unit,
    /** Graded: got it (right) or forgot (left), and how far the card had been dragged. */
    onAnswer: (gotIt: Boolean, from: Float) -> Unit,
    modifier: Modifier = Modifier,
    /** Allow swiping Forgot / Got it from the front before revealing. */
    swipeBeforeReveal: Boolean = false,
    /** Comes in with a small scale and fade (the card after an answered one). */
    entering: Boolean = false,
    /** Not a live card but the one that was just answered, leaving in the direction of its answer. */
    leave: Leaving? = null,
    onLeft: () -> Unit = {},
    onScrolled: (Int) -> Unit = {},
    /** The part of the sentence being looked up. */
    lookedUp: IntRange? = null,
    /** A tap on a character of the sentence, or on the card's word (null), once the answer shows. */
    onLookUp: (Int?) -> Unit = {},
    /** Where the foot of the tapped line stands on the screen, told before [onLookUp]. */
    onTapped: (Float) -> Unit = {},
    /** Told how to find the character of the shown sentence under a point of the screen. */
    onSentencePlaced: (((Offset) -> Int?)?) -> Unit = {},
    /** The ways out offered for a word forgotten again and again. */
    onAddNote: () -> Unit = {},
    onSuspend: () -> Unit = {},
) {
    val tappedNow by rememberUpdatedState(onTapped)
    val lookUpNow by rememberUpdatedState(onLookUp)
    val sentence = card.sentence.takeIf { showSentence }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val swipeThreshold = remember(card.wordId) { HapticThreshold() }
    val canSwipeNow by rememberUpdatedState(revealed || swipeBeforeReveal)
    val answerNow by rememberUpdatedState(onAnswer)
    val settle = motionSpring<Float>(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium)
    val settleNow by rememberUpdatedState(settle)
    val motionOn = LocalMotionEnabled.current
    val enter = remember { Animatable(if (entering && motionOn) 0f else 1f) }
    val leaveSpec = motionTween<Float>(LEAVE_MS, LEAVE_EASING)
    val leaveProgress = remember { Animatable(0f) }
    val enterSpec = motionTween<Float>(ENTER_MS)
    LaunchedEffect(Unit) { enter.animateTo(1f, enterSpec) }
    val frontText = sentence?.text ?: card.expression
    val description = if (revealed) {
        val meaning = card.gloss.ifBlank { stringResource(Res.string.review_no_meaning) }
        if (card.note.isEmpty()) {
            stringResource(Res.string.review_card_back, frontText, card.shownReading, meaning)
        } else {
            stringResource(Res.string.review_card_back_note, frontText, card.shownReading, meaning, card.note)
        }
    } else {
        stringResource(Res.string.review_card_front, frontText)
    }
    val forgotLabel = stringResource(Res.string.review_forgot)
    val gotItLabel = stringResource(Res.string.review_got_it)
    val showLabel = stringResource(Res.string.review_show_answer)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val distance = constraints.maxWidth * SWIPE_FRACTION
        if (leave != null) {
            LaunchedEffect(leave) {
                leaveProgress.animateTo(1f, leaveSpec)
                onLeft()
            }
        }
        val leaveTarget = (if (leave?.gotIt == true) 1f else -1f) * constraints.maxWidth
        val x = if (leave != null) leave.from + (leaveTarget - leave.from) * leaveProgress.value else offset.value
        val progress = (x / distance).coerceIn(-1f, 1f)
        val tint = when {
            progress < 0 -> MaterialTheme.colorScheme.errorContainer
            else -> gotItColors().primaryContainer
        }
        val eInk = LocalEInk.current
        val containerColor = lerp(MaterialTheme.colorScheme.surfaceContainerHigh, tint, abs(progress) * 0.8f)
        val cardShape = RoundedCornerShape(28.dp)
        val eInkBorder = if (eInk) {
            BorderStroke(
                width = if (abs(progress) >= 1f) 2.5.dp else 1.dp,
                color = if (abs(progress) >= 1f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            )
        } else {
            null
        }
        val cardTransform = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = x
                rotationZ = progress * 4f
                val appear = enter.value
                scaleX = ENTER_SCALE + (1f - ENTER_SCALE) * appear
                scaleY = scaleX
                val leaveAlpha = 1f - ((leaveProgress.value - 0.5f) * 2f).coerceIn(0f, 1f)
                alpha = appear * leaveAlpha
            }
        // What the card has inside its padding.
        val roomHeight = maxHeight - CARD_PADDING * 2
        // Asked for while the front is read, so the back comes whole.
        val pitch = rememberPitch(card.expression, card.reading, card.deckPitch)
        val further = rememberFurtherMeanings(card.expression, card.reading, card.gloss, wanted = !card.deckMeaning || card.sentenceIsOwn, beside = card.deckMeaning)
        val changes = pictures?.changes?.collectAsStateWithLifecycle()?.value
        val picture by produceState(pictures?.loaded(card.sentence), card.sentence, pictures, changes) {
            value = card.sentence?.takeIf { it.manga != null }?.let { pictures?.load(it) }
        }
        val deckPicture by produceState<ImageBitmap?>(null, card.picture) { value = card.picture?.let { loadPicture(it) } }
        val scroll = rememberScrollState()
        var backTop by remember { mutableIntStateOf(0) }
        val viewport = constraints.maxHeight
        val glance = with(LocalDensity.current) { ANSWER_GLANCE.toPx() }
        if (leave == null) {
            LaunchedEffect(Unit) { snapshotFlow { scroll.value }.collect { onScrolled(it) } }
            // Under a long sentence (or with large letters) the answer would come out of sight: the card moves up to it.
            LaunchedEffect(revealed) {
                if (!revealed) return@LaunchedEffect
                snapshotFlow { backTop }.first { it > 0 }
                if (backTop + glance <= scroll.value + viewport) return@LaunchedEffect
                val target = minOf((backTop - viewport * ANSWER_AT).toInt(), scroll.maxValue)
                if (target <= scroll.value) return@LaunchedEffect
                if (motionOn) scroll.animateScrollTo(target, tween(SCROLL_MS)) else scroll.scrollTo(target)
            }
        }
        // The sentence, its words to be tapped once the answer shows; on the front, or on the back of a card that asks for the word alone.
        val sentenceText: @Composable (ReviewSentence, TextStyle) -> Unit = { sentence, style ->
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
            if (revealed && leave == null) {
                DisposableEffect(sentence) {
                    onSentencePlaced { point ->
                        val at = place?.takeIf { it.isAttached }
                        val inside = at?.localPositionOf(at.findRootCoordinates(), point)
                        val text = layout
                        if (inside == null || text == null || inside.y < 0 || inside.y > text.size.height) {
                            null
                        } else {
                            text.characterAt(inside)?.also { tappedNow(at.localToRoot(Offset(0f, text.getLineBottom(text.getLineForOffset(it)))).y) }
                        }
                    }
                    onDispose { onSentencePlaced(null) }
                }
            }
            Text(
                marked(sentence, lookedUp),
                style = style.ja(),
                textAlign = if (sentence.text.length > LONG_SENTENCE_CHARS) TextAlign.Start else TextAlign.Center,
                onTextLayout = { layout = it },
                modifier = Modifier
                    .onGloballyPositioned { place = it }
                    .fillMaxWidth()
                    .then(
                        if (revealed) {
                            Modifier.pointerInput(sentence) { 
                                detectTapGestures { tap ->
                                    val text = layout ?: return@detectTapGestures
                                    val at = text.characterAt(tap) ?: return@detectTapGestures
                                    place?.takeIf { it.isAttached }?.let { tappedNow(it.localToRoot(Offset(0f, text.getLineBottom(text.getLineForOffset(at)))).y) }
                                    lookUpNow(at)
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        val cardBody: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (leave == null) {
                            Modifier
                                .then(if (!revealed) Modifier.clickable(onClickLabel = showLabel, onClick = onReveal) else Modifier)
                                .fadingEdges(scroll)
                                .verticalScroll(scroll)
                        } else {
                            Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset { IntOffset(0, -leave.scrolled) }
                        },
                    )
                    .padding(CARD_PADDING),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              // The front keeps its place when the answer comes: the eye stays on the sentence.
              FrontAndBack(minHeight = roomHeight, onBackTop = { backTop = it }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    if (card.isNew) {
                        Text(
                            stringResource(if (card.secondTime) Res.string.review_second_label else Res.string.review_new_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    // The front reveals the answer wherever it is tapped; with the answer there, words are looked up as in a book.
                    val word = if (revealed) Modifier.pointerInput(card.wordId) { detectTapGestures { lookUpNow(null) } } else Modifier
                    if (sentence != null) {
                        sentenceText(sentence, MaterialTheme.typography.headlineSmall)
                    } else {
                        Text(card.expression, style = MaterialTheme.typography.displaySmall.ja(), textAlign = TextAlign.Center, modifier = word)
                    }
                }
                AnimatedVisibility(
                    visible = revealed,
                    enter = if (motionOn) {
                        fadeIn(motionTween(REVEAL_MS)) + slideInVertically(motionTween(REVEAL_MS)) { it / 12 }
                    } else {
                        EnterTransition.None
                    },
                    exit = ExitTransition.None,
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(16.dp))
                    val reading = card.shownReading.takeIf { it.isNotEmpty() && it != card.expression }
                    if (sentence != null) {
                        // The word on its own, the largest thing on the back. Its reading stands there once:
                        // with its accent when that is known, over the kanji otherwise.
                        Box(Modifier.pointerInput(card.wordId) { detectTapGestures { lookUpNow(null) } }) { when {
                            pitch.isEmpty() -> Headword(remember(card) { Furigana.shown(card.expression, card.reading, card.furigana) }, large = true)
                            card.reading.isEmpty() || card.reading == card.expression ->
                                PitchReading(pitch, style = MaterialTheme.typography.headlineLarge)
                            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(card.expression, style = MaterialTheme.typography.headlineLarge.ja())
                                PitchReading(pitch, Modifier.padding(top = 8.dp), MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal))
                            }
                        } }
                        Spacer(Modifier.height(10.dp))
                    } else if (reading != null) {
                        val style = MaterialTheme.typography.headlineSmall
                        if (pitch.isEmpty()) Text(reading, style = style.ja(), textAlign = TextAlign.Center) else PitchReading(pitch, style = style)
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(
                        card.gloss.ifBlank { stringResource(Res.string.review_no_meaning) },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal).ja(),
                        textAlign = TextAlign.Center,
                    )
                    for (meaning in further) {
                        Text(
                            meaning,
                            style = MaterialTheme.typography.bodyMedium.ja(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (sentence == null) card.sentence?.let {
                        Spacer(Modifier.height(16.dp))
                        sentenceText(it, MaterialTheme.typography.titleLarge)
                    }
                    if (card.sentence != null && card.sentenceMeaning.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            card.sentenceMeaning,
                            // Slanted, so it isn't taken for another meaning of the word.
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (card.note.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            stringResource(Res.string.review_note_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            card.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (card.forgotten >= OFTEN_FORGOTTEN) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            stringResource(if (card.note.isEmpty()) Res.string.review_often_forgotten else Res.string.review_often_forgotten_noted, card.forgotten),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        FlowRow(horizontalArrangement = Arrangement.Center) {
                            TextButton(onClick = onAddNote) { Text(stringResource(if (card.note.isEmpty()) Res.string.review_add_note else Res.string.review_edit_note)) }
                            TextButton(onClick = onSuspend) { Text(stringResource(Res.string.review_suspend)) }
                        }
                    }
                    picture?.let {
                        Spacer(Modifier.height(16.dp))
                        // All of it in sight below a sentence of three lines; a tap makes it large.
                        val high = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.24f
                        MangaPictureView(it, Modifier.widthIn(max = 420.dp).heightIn(max = high.coerceIn(160.dp, 280.dp)))
                    }
                    deckPicture?.let {
                        Spacer(Modifier.height(16.dp))
                        // As large as the card has room for: cut off at its edge a picture says little.
                        var above by remember(card.wordId) { mutableStateOf(0f) }
                        val room = roomHeight - with(LocalDensity.current) { (backTop + above).toDp() }
                        Image(it, contentDescription = null, modifier = Modifier.onPlaced { at -> above = at.positionInParent().y }.widthIn(max = 420.dp).heightIn(max = room.coerceIn(120.dp, 200.dp)).clip(RoundedCornerShape(12.dp)))
                    }
                    val title = card.sentence?.bookTitle
                    if (!title.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(Res.string.review_from_book, title),
                            style = MaterialTheme.typography.labelMedium.ja(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    card.deckSentence?.let { theirs ->
                        // What the deck teaches the word with stays, below the reader's own sentence.
                        Spacer(Modifier.height(16.dp))
                        Text(
                            stringResource(Res.string.review_from_book, card.deckName),
                            style = MaterialTheme.typography.labelMedium.ja(),
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                        )
                        Text(marked(theirs, null), style = MaterialTheme.typography.bodyLarge.ja(), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                        if (card.deckSentenceMeaning.isNotEmpty()) Text(
                            card.deckSentenceMeaning,
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                  }
                }
              }
            }
        }
        if (leave != null) {
            // Non-interactive ghost: plain Box without Surface/Card or verticalScroll so taps pass straight to the next card.
            Box(
                modifier = cardTransform
                    .clip(cardShape)
                    .background(containerColor, cardShape)
                    .then(if (eInkBorder != null) Modifier.border(eInkBorder, cardShape) else Modifier)
                    .clearAndSetSemantics {},
            ) {
                cardBody()
            }
        } else {
            Card(
                shape = cardShape,
                border = eInkBorder,
                modifier = cardTransform
                    .pointerInput(distance) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                swipeThreshold.reset()
                                val moved = offset.value
                                scope.launch {
                                    when {
                                        canSwipeNow && moved <= -distance -> answerNow(false, moved)
                                        canSwipeNow && moved >= distance -> answerNow(true, moved)
                                        else -> offset.animateTo(0f, settleNow)
                                    }
                                }
                            },
                            onDragCancel = {
                                swipeThreshold.reset()
                                scope.launch { offset.animateTo(0f, settleNow) }
                            },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                if (canSwipeNow) {
                                    val next = (offset.value + amount).coerceIn(-distance * 1.4f, distance * 1.4f)
                                    swipeThreshold.update(abs(next) >= distance)?.let(haptics::perform)
                                    scope.launch { offset.snapTo(next) }
                                }
                            },
                        )
                    }
                    .clearAndSetSemantics {
                        contentDescription = description
                        if (!revealed) {
                            role = Role.Button
                            onClick(label = showLabel) { onReveal(); true }
                        }
                        if (revealed || swipeBeforeReveal) {
                            customActions = listOf(
                                CustomAccessibilityAction(forgotLabel) { answerNow(false, 0f); true },
                                CustomAccessibilityAction(gotItLabel) { answerNow(true, 0f); true },
                            )
                        }
                    },
                colors = CardDefaults.cardColors(containerColor = containerColor),
            ) {
                cardBody()
            }
        }
    }
}

/** A deck's picture, small enough for a card; null if it can't be shown. */
internal suspend fun loadPicture(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
    try {
        decodePictureWithin(file.readBytes(), MAX_PICTURE_SIDE)
    } catch (e: IOException) {
        HonmaniLog.w("Honmani.decks", "No picture for a card", e)
        null
    }
}

private const val MAX_PICTURE_SIDE = 1024
private val CARD_PADDING = 20.dp

/** In a wide window: longer lines are hard to follow. */
private val CARD_MAX_WIDTH = 760.dp

/** What must be seen of the answer without scrolling: the word and the start of its meaning. */
private val ANSWER_GLANCE = 170.dp

/** Where the answer comes to stand otherwise, as a share of the card: the end of the sentence stays above it. */
private const val ANSWER_AT = 0.3f
private const val SCROLL_MS = 350

/**
 * The front in the upper part of the card and the back below it. The front moves up only when the back
 * needs the room; both together may be taller than [minHeight] (the card then scrolls).
 */
@Composable
private fun FrontAndBack(minHeight: Dp, onBackTop: (Int) -> Unit, content: @Composable () -> Unit) {
    Layout(content = content) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val front = placeables.first()
        val back = placeables.drop(1)
        val backHeight = back.sumOf { it.height }
        val room = minHeight.roundToPx()
        val height = maxOf(room, front.height + backHeight)
        val top = minOf(((room - front.height) * FRONT_BIAS).toInt(), height - front.height - backHeight).coerceAtLeast(0)
        if (backHeight > 0) onBackTop(top + front.height)
        layout(constraints.maxWidth, height) {
            front.place((constraints.maxWidth - front.width) / 2, top)
            var y = top + front.height
            for (part in back) {
                part.place((constraints.maxWidth - part.width) / 2, y)
                y += part.height
            }
        }
    }
}

/** Where the front stands in the room left over: a little above the middle, as the back comes below it. */
private const val FRONT_BIAS = 0.3f

/** The sentence with the looked-up word set apart. */
@Composable
private fun marked(sentence: ReviewSentence, lookedUp: IntRange? = null): AnnotatedString {
    val background = SpanStyle(background = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    val highlight = SpanStyle(
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        textDecoration = if (LocalEInk.current) TextDecoration.Underline else TextDecoration.None,
    )
    return buildAnnotatedString {
        append(sentence.text.substring(0, sentence.start))
        withStyle(highlight) { append(sentence.text.substring(sentence.start, sentence.end)) }
        append(sentence.text.substring(sentence.end))
        if (lookedUp != null && !lookedUp.isEmpty() && lookedUp.first >= 0 && lookedUp.last < sentence.text.length) {
            addStyle(background, lookedUp.first, lookedUp.last + 1)
        }
    }
}

/** The character under [tap]; null beside the text. */
internal fun TextLayoutResult.characterAt(tap: Offset): Int? {
    val line = getLineForVerticalPosition(tap.y)
    if (tap.y < 0 || tap.y > size.height || tap.x < getLineLeft(line) || tap.x > getLineRight(line)) return null
    // The offset is the nearest gap between two characters: the one before it when the finger is left of the gap.
    val near = getOffsetForPosition(tap)
    val at = if (near > getLineStart(line) && tap.x < getHorizontalPosition(near, true)) near - 1 else near
    return at.takeIf { it < layoutInput.text.length }
}

/**
 * The word's and the sentence's speaker buttons, above the answer buttons on the front and the back. Short labels
 * (TalkBack reads the longer description); at a large font the second button wraps to its own line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Speakers(
    withSentence: Boolean,
    speaking: ReviewSpeaking,
    onWord: () -> Unit,
    onSentence: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        SpeakerButton(
            label = Res.string.review_speaker_word,
            description = Res.string.review_speak_word,
            playing = speaking == ReviewSpeaking.WORD,
            onClick = onWord,
        )
        if (withSentence) {
            SpeakerButton(
                label = Res.string.review_speaker_sentence,
                description = Res.string.review_speak_sentence,
                playing = speaking == ReviewSpeaking.SENTENCE,
                onClick = onSentence,
            )
        }
    }
}

@Composable
private fun SpeakerButton(
    @androidx.annotation.StringRes label: StringResource,
    @androidx.annotation.StringRes description: StringResource,
    playing: Boolean,
    onClick: () -> Unit,
) {
    val spoken = stringResource(if (playing) Res.string.review_stop_audio else description)
    TextButton(
        onClick = onClick,
        colors = if (playing) {
            ButtonDefaults.textButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        } else {
            ButtonDefaults.textButtonColors()
        },
        modifier = Modifier.semantics { contentDescription = spoken },
    ) {
        Icon(
            painterResource(if (playing) Res.drawable.ic_stop else Res.drawable.ic_listen),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(if (playing) Res.string.review_speaker_stop else label),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** An answer and, small under it, when the card comes back after it. */
@Composable
private fun AnswerLabel(answer: String, next: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(answer, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (next != null) Text(next, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AnswerButtons(revealed: Boolean, nextDays: Int?, asksAgain: Boolean, /** No other card is left: a forgotten one comes at once. */ last: Boolean, swipeHint: Boolean, onReveal: () -> Unit, onForgot: () -> Unit, onGotIt: () -> Unit) {
    // Brief guard after reveal so an accidental double tap on "Show answer" never grades the card.
    // Guarded in onClick rather than enabled so outgoing buttons never flash disabled during Crossfade.
    var gradeReady by remember { mutableStateOf(revealed) }
    LaunchedEffect(revealed) {
        if (revealed) {
            gradeReady = false
            delay(GRADE_GUARD_MS)
            gradeReady = true
        }
    }
    val eInk = LocalEInk.current
    // Its room stays for the rest of the session once the hint is gone, or the buttons would move from under the thumb.
    var hintRoom by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(swipeHint) { if (swipeHint) hintRoom = true }
    Crossfade(
        targetState = revealed,
        animationSpec = motionTween(REVEAL_MS),
        label = "answer buttons",
    ) { isRevealed ->
        if (!isRevealed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { if (!revealed) onReveal() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = BUTTON_HEIGHT),
                ) { Text(stringResource(Res.string.review_show_answer)) }
                // In the place of the line under the answers, so nothing moves when the card turns.
                if (swipeHint || hintRoom) Text(
                    stringResource(Res.string.review_first_question),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp).then(if (swipeHint) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}),
                )
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { if (revealed && gradeReady) onForgot() },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = if (eInk) 1f else 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = BUTTON_HEIGHT),
                    ) { AnswerLabel(stringResource(Res.string.review_forgot), stringResource(if (last) Res.string.review_next_at_once else Res.string.review_next_forgot)) }
                    Button(
                        onClick = { if (revealed && gradeReady) onGotIt() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = BUTTON_HEIGHT),
                    ) { AnswerLabel(
                        stringResource(Res.string.review_got_it),
                        if (asksAgain) stringResource(Res.string.review_next_once_more) else nextDays?.let { pluralStringResource(Res.plurals.review_next_got_it, it, it) },
                    ) }
                }
                if (swipeHint || hintRoom) Text(
                    stringResource(Res.string.review_swipe_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp).then(if (swipeHint) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}),
                )
            }
        }
    }
}

@Composable
private fun Finished(
    state: ReviewUiState,
    onClose: () -> Unit,
    continueBook: ReadNext.Continue?,
    onOpenBook: (Long) -> Unit,
    /** Starts a short extra session of the cards the daily limit kept back. */
    onReviewMore: () -> Unit,
    /** Goes on with today's cards after a group of its own. */
    onReviewToday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val answered = state.forgotten + state.remembered
    val motionOn = LocalMotionEnabled.current
    // Plays once when the session ends; the saved flag keeps a rotation from playing it again.
    var played by rememberSaveable { mutableStateOf(false) }
    val rewarding = motionOn && !played && answered > 0
    val pop = remember { Animatable(if (rewarding) 0f else 1f) }
    val burst = remember { Animatable(if (rewarding) 0f else 1f) }
    // The pop overshoots on purpose: the session's reward.
    val popSpec = motionBounce<Float>(Spring.DampingRatioMediumBouncy)
    val burstSpec = motionTween<Float>(BURST_MS, LinearOutSlowInEasing)
    LaunchedEffect(Unit) {
        if (rewarding) {
            played = true
            launch { pop.animateTo(1f, popSpec) }
            burst.animateTo(1f, burstSpec)
        }
    }
    val accents = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
    )
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
        // Burst dots draw unclipped behind the check circle so the layout doesn't waste 128 dp of dead height.
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(bottom = 16.dp)
                .size(CHECK_SIZE)
                .drawBehind {
                    if (motionOn && burst.value < 1f) {
                        val t = burst.value
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        val from = size.minDimension / 4f
                        val reach = BURST_AREA.toPx() / 2f
                        for (i in 0 until BURST_DOTS) {
                            val angle = i * (2f * PI.toFloat() / BURST_DOTS) + (i % 3) * 0.07f
                            val far = from + (reach - from) * (0.65f + 0.35f * ((i * 7) % 5) / 4f)
                            val r = from + (far - from) * t
                            drawCircle(
                                color = accents[i % accents.size],
                                radius = (if (i % 2 == 0) 4.dp else 3.dp).toPx() * (1f - 0.5f * t),
                                center = Offset(centre.x + cos(angle) * r, centre.y + sin(angle) * r),
                                alpha = (1f - t * t).coerceIn(0f, 1f),
                            )
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(CHECK_SIZE / 2),
                )
            }
        }
        Text(
            stringResource(Res.string.review_done_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (answered > 0) {
                // The positive first; a part that is zero is left out.
                // Done in two goes: the day's words, as the list of those forgotten today has them.
                val words = if (state.today > 0) state.today else state.remembered
                val missed = if (state.today > 0) state.missed.size else state.wordsForgotten
                val remembered = pluralStringResource(Res.plurals.review_done_remembered_today.takeIf { state.today > 0 } ?: Res.plurals.review_done_remembered, words, words)
                val again = pluralStringResource(Res.plurals.review_done_again, missed, missed)
                when {
                    missed == 0 -> remembered
                    words == 0 -> again
                    else -> stringResource(Res.string.review_done_counts, remembered, again)
                }
            } else if (state.heldBack > 0) {
                stringResource(Res.string.review_done_limit_reached)
            } else {
                stringResource(Res.string.review_done_empty)
            },
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            // The card TalkBack was on is gone: the end of the session is read out.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (answered > 0) {
            Spacer(Modifier.height(20.dp))
            SessionFigures(state)
        }
        if (state.newlyKnown.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            val shown = state.newlyKnown.take(KNOWN_WORDS_SHOWN).joinToString(" · ")
            val more = state.newlyKnown.size - KNOWN_WORDS_SHOWN
            Text(
                if (more > 0) stringResource(Res.string.review_done_known_words_more, shown, more) else stringResource(Res.string.review_done_known_words, shown),
                style = MaterialTheme.typography.bodyMedium.ja(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (state.missed.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Missed(state.missed)
        }
        if (state.heldBack > 0) {
            Spacer(Modifier.height(20.dp))
            val more = minOf(state.heldBack, ReviewViewModel.MORE_CARDS)
            StillToDo(
                pluralStringResource(Res.plurals.review_done_held_back, state.heldBack, state.heldBack),
                pluralStringResource(Res.plurals.review_more, more, more),
                onReviewMore,
            )
        }
        if (state.dueToday > 0) {
            Spacer(Modifier.height(20.dp))
            StillToDo(
                pluralStringResource(Res.plurals.review_done_still_today, state.dueToday, state.dueToday),
                stringResource(Res.string.review_go_on_today),
                onReviewToday,
            )
        }
        Spacer(Modifier.height(24.dp))
        if (continueBook != null) {
            Button(onClick = { onOpenBook(continueBook.bookId) }) {
                Text(
                    stringResource(Res.string.review_continue_reading, continueBook.title),
                    style = LocalTextStyle.current.ja(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onClose) { Text(stringResource(Res.string.review_done_close)) }
        } else {
            Button(onClick = onClose) { Text(stringResource(Res.string.review_done_close)) }
        }
        }
    }
}

/** The session in figures: its time, the words it moved to Known and the reviews due tomorrow. Wraps at a large font. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionFigures(state: ReviewUiState) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Figure(statsDuration(state.millis / 1000), stringResource(Res.string.review_done_time))
        val known = state.newlyKnown.size
        if (known > 0) Figure(known.toString(), pluralStringResource(Res.plurals.review_done_now_known, known))
        state.tomorrow?.let { Figure(it.toString(), stringResource(Res.string.review_done_tomorrow)) }
    }
}

@Composable
private fun Figure(value: String, label: String) {
    // One stop for TalkBack: "3, now Known".
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = FIGURE_WIDTH)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** The words forgotten today, once more with reading and meaning: the ones a second look helps most. */
@Composable
private fun Missed(words: List<MissedWord>) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(Res.string.review_done_missed),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            for (word in words.take(MISSED_SHOWN)) {
                Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(word.expression, style = MaterialTheme.typography.titleMedium.ja(), modifier = Modifier.alignByBaseline())
                        if (word.reading.isNotBlank() && word.reading != word.expression) {
                            Text(
                                word.reading,
                                style = MaterialTheme.typography.bodyMedium.ja(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                    }
                    Text(word.gloss, style = MaterialTheme.typography.bodyMedium.ja(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            val more = words.size - MISSED_SHOWN
            if (more > 0) {
                Text(
                    pluralStringResource(Res.plurals.review_done_missed_more, more, more),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Cards there still are today, gently, with a [button] for whoever wants to go on. */
@Composable
private fun StillToDo(text: String, button: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(button, textAlign = TextAlign.Center)
            }
        }
    }
}

/** A card that was just answered, kept on screen while it leaves. [key] is the card's [cardKey]. */
private class Leaving(
    val card: ReviewCardUi,
    val revealed: Boolean,
    val showSentence: Boolean,
    val key: Pair<Long, Int>,
    val gotIt: Boolean,
    /** Where the card was when answered (a swipe's drag), 0 for a button. */
    val from: Float,
    val scrolled: Int,
)

/** Identifies the card shown: the same word can come back after a lapse, but not at the same count. */
private fun cardKey(state: ReviewUiState): Pair<Long, Int> =
    (state.card?.wordId ?: 0L) to (state.forgotten + state.remembered)

private const val LEAVE_MS = 200
private val LEAVE_EASING = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private const val ENTER_MS = 180
private const val REVEAL_MS = 180
private const val GRADE_GUARD_MS = 280L
private const val LONG_SENTENCE_CHARS = 20
private const val ENTER_SCALE = 0.96f
private const val BURST_MS = 900
private const val BURST_DOTS = 24
private const val KNOWN_WORDS_SHOWN = 12
private const val MISSED_SHOWN = 8
private val FIGURE_WIDTH = 88.dp
private val CHECK_SIZE = 72.dp
private val BURST_AREA = 200.dp
private val BUTTON_HEIGHT = 56.dp
private const val SWIPE_FRACTION = 0.3f
private const val SCRIM_ALPHA = 0.32f

/** Room between the looked-up line and the panel. */
private val LINE_ABOVE_PANEL = 12.dp

/** A centred spinner that shows only once loading takes a moment, so a fast load doesn't flash it. */
@Composable
private fun LoadingSpinner(modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SPINNER_DELAY_MS)
        shown = true
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (shown) MotionSpinner()
    }
}

private const val SPINNER_DELAY_MS = 300L
