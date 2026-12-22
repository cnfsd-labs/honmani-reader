package app.honmani.reader.ui.reader

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.AppContainer
import app.honmani.reader.data.stats.ReadingTracker
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.readaloud.AudiobookPhase
import app.honmani.reader.readaloud.AudiobookProblem
import app.honmani.reader.readaloud.AudiobookState
import app.honmani.reader.readaloud.LiveVoice
import app.honmani.reader.readaloud.PronunciationRules
import app.honmani.reader.readaloud.ReadAloudController
import app.honmani.reader.readaloud.ReadAloudPhase
import app.honmani.reader.readaloud.ReadAloudState
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.audiobook_change
import app.honmani.reader.sharedui.resources.audiobook_close
import app.honmani.reader.sharedui.resources.audiobook_doubtful
import app.honmani.reader.sharedui.resources.audiobook_ended
import app.honmani.reader.sharedui.resources.audiobook_loading
import app.honmani.reader.sharedui.resources.audiobook_next
import app.honmani.reader.sharedui.resources.audiobook_previous
import app.honmani.reader.sharedui.resources.audiobook_problem
import app.honmani.reader.sharedui.resources.read_aloud_ended
import app.honmani.reader.sharedui.resources.read_aloud_problem
import app.honmani.reader.sharedui.resources.read_aloud_voice_settings
import app.honmani.reader.ui.anki.label
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.motionSpatialFast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import org.jetbrains.compose.resources.stringResource

/**
 * The reader's two voices, one at a time: read aloud (the phone's voice) and the audiobook (the same
 * bar and the same marks on the page, but the book follows a recording).
 */
@Stable
internal class ReaderAudio(
    val readAloud: ReadAloudController,
    val audiobook: AudiobookSession,
    /** What both tell the page (read-aloud.js). */
    val pageMessages: Flow<String>,
    private val rules: Array<PronunciationRules>,
    readAloudState: State<ReadAloudState>,
    audiobookState: State<AudiobookState>,
) {
    val readAloudState by readAloudState
    val audiobookState by audiobookState

    /** The open book's "read this as that" list. */
    var pronunciationRules: PronunciationRules
        get() = rules[0]
        set(value) {
            rules[0] = value
        }

    /** Sound is playing: the voice speaking or the recording running. */
    val playing: Boolean
        get() = readAloudState.phase == ReadAloudPhase.SPEAKING || audiobookState.phase == AudiobookPhase.PLAYING

    /** Sound is playing now, from the voices themselves (the screen's state stands still in the background). */
    val playingNow: Boolean
        get() = readAloud.state.value.phase == ReadAloudPhase.SPEAKING ||
            audiobook.controller.state.value.phase == AudiobookPhase.PLAYING

    /** Plays the open book's audiobook from where it was left (the dialog's Play, the snackbar's, "Continue listening"). */
    fun play(id: Long) {
        readAloud.close()
        val phase = audiobook.controller.state.value.phase
        if (phase == AudiobookPhase.PAUSED || phase == AudiobookPhase.ENDED) {
            audiobook.controller.play()
        } else if (phase != AudiobookPhase.PLAYING) {
            audiobook.start(id)
        }
    }
}

/**
 * The voices of the reader screen and what goes with them while they run: the screen stays on,
 * listening time is counted and interface sounds keep quiet.
 */
@Composable
internal fun rememberReaderAudio(container: AppContainer, tracker: ReadingTracker, scope: CoroutineScope): ReaderAudio {
    val context = LocalContext.current
    val readAloudMessages = remember { Channel<String>(Channel.UNLIMITED) }
    val audiobookMessages = remember { Channel<String>(Channel.UNLIMITED) }
    val pageMessages = remember { merge(readAloudMessages.receiveAsFlow(), audiobookMessages.receiveAsFlow()) }
    // The open book's "read this as that" list, set below once the book is known.
    val pronunciationRules = remember { arrayOf(PronunciationRules.EMPTY) }
    val readAloud = remember {
        // The spoken text is only logged by a debug build.
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        ReadAloudController(
            voice = LiveVoice(context),
            toPage = { readAloudMessages.trySend(it) },
            initialRate = container.readAloudSettings.rate.value,
            saveRate = container.readAloudSettings::setRate,
            onSpoken = tracker::onActivity,
            log = { if (debuggable) HonmaniLog.i("ReadAloud", it) },
            pronunciations = { pronunciationRules[0] },
        )
    }
    val readAloudStateHolder = readAloud.state.collectAsStateWithLifecycle()
    val readAloudState by readAloudStateHolder
    // The audiobook: the same bar and the same marks on the page, but the book follows a recording.
    val audiobook = remember {
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        AudiobookSession(
            context = context,
            container = container,
            scope = scope,
            toPage = { audiobookMessages.trySend(it) },
            onPlaying = tracker::onActivity,
            log = { if (debuggable) HonmaniLog.i("Audiobook", it) },
        )
    }
    val audiobookStateHolder = audiobook.controller.state.collectAsStateWithLifecycle()
    val audiobookState by audiobookStateHolder
    // The engine, the focus and the queue go with the reader.
    DisposableEffect(readAloud) { onDispose { readAloud.close() } }
    DisposableEffect(audiobook) { onDispose { audiobook.close() } }
    // About five times a second while the audio plays, the page is told which subtitle is heard.
    // Follows the controller's own flow, not the screen's state, which stops updating with the screen off.
    LaunchedEffect(audiobook) {
        tickAudiobookWhileRunning(audiobook.controller.state, audiobook.controller::tick)
    }
    // The screen stays on while the book is read aloud, and not a moment longer.
    val rootView = LocalView.current
    // The window flag, not View.keepScreenOn: that one is only passed on at the next frame, which
    // a stopped or still screen never draws.
    val keepScreenOn = readAloudState.running || audiobookState.running
    // Time with sound playing (the voice speaking or the recording running) is also counted as listening;
    // a pause, the end, a problem or leaving the book (both close) all clear it.
    val audioPlaying = readAloudState.phase == ReadAloudPhase.SPEAKING || audiobookState.phase == AudiobookPhase.PLAYING
    DisposableEffect(audioPlaying) {
        tracker.setAudioPlaying(audioPlaying)
        onDispose { tracker.setAudioPlaying(false) }
    }
    // Interface sounds keep quiet over speech.
    DisposableEffect(keepScreenOn) {
        container.uiSounds.readerSpeaking = keepScreenOn
        onDispose { container.uiSounds.readerSpeaking = false }
    }
    DisposableEffect(rootView, keepScreenOn) {
        val window = rootView.context.findActivity()?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    return remember { ReaderAudio(readAloud, audiobook, pageMessages, pronunciationRules, readAloudStateHolder, audiobookStateHolder) }
}

/**
 * The bar of whichever voice is on, at the bottom of the book, and the button that returns the page
 * to what is being read. [onBarHeight] reports the room the bar takes.
 */
@Composable
internal fun BoxScope.ReaderAudioBars(
    audio: ReaderAudio,
    overlays: ReaderOverlays,
    readAloudBarShown: Boolean,
    audiobookBarShown: Boolean,
    readAloudBarHeight: Dp,
    onBarHeight: (Dp) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val motion = LocalMotionEnabled.current
    val barSlide = motionSpatial<IntOffset>()
    val barFade = motionEffects<Float>()
    val barEnter = if (motion) slideInVertically(barSlide) { it } + fadeIn(barFade) else EnterTransition.None
    val barExit = if (motion) slideOutVertically(barSlide) { it } + fadeOut(barFade) else ExitTransition.None
    // Back ends read aloud first (composed after the WebView, so it comes before its back);
    // the lookup panel's own handler is composed later still and closes the panel before this.
    BackHandler(enabled = readAloudBarShown) { audio.readAloud.close() }
    AnimatedVisibility(
        visible = readAloudBarShown,
        enter = barEnter,
        exit = barExit,
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        val problem = audio.readAloudState.problem
        val ended = audio.readAloudState.phase == ReadAloudPhase.ENDED
        ReadAloudBar(
            playing = audio.readAloudState.running,
            rate = audio.readAloudState.rate,
            onPlayPause = audio.readAloud::togglePlay,
            onPrevious = audio.readAloud::previous,
            onNext = audio.readAloud::next,
            onRateChange = audio.readAloud::setRate,
            onClose = audio.readAloud::close,
            onMainBarHeightPx = { if (readAloudBarShown) onBarHeight(with(density) { it.toDp() }) },
            message = when {
                audio.readAloudState.phase == ReadAloudPhase.PROBLEM && problem != null ->
                    stringResource(Res.string.read_aloud_problem, stringResource(problem.label()))
                ended -> stringResource(Res.string.read_aloud_ended)
                else -> null
            },
            messageAction = if (audio.readAloudState.phase == ReadAloudPhase.PROBLEM) stringResource(Res.string.read_aloud_voice_settings) else null,
            onMessageAction = { openVoiceSettings(context) },
        )
    }
    // The audiobook's bar goes the same way: Back closes it, the book stays.
    BackHandler(enabled = audiobookBarShown) { audio.audiobook.close() }
    AnimatedVisibility(
        visible = audiobookBarShown,
        enter = barEnter,
        exit = barExit,
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        val problem = audio.audiobookState.problem
        val audiobookPhase = audio.audiobookState.phase
        val needsFiles = audiobookPhase == AudiobookPhase.PROBLEM && problem != AudiobookProblem.BOOK_UNSUPPORTED
        ReadAloudBar(
            playing = audio.audiobookState.running,
            rate = audio.audiobookState.rate,
            onPlayPause = audio.audiobook.controller::togglePlay,
            onPrevious = audio.audiobook.controller::previous,
            onNext = audio.audiobook.controller::next,
            onRateChange = audio.audiobook.controller::setRate,
            onClose = audio.audiobook::close,
            offsetMs = audio.audiobookState.offsetMs,
            onOffsetChange = audio.audiobook.controller::setOffsetMs,
            onMainBarHeightPx = { if (audiobookBarShown) onBarHeight(with(density) { it.toDp() }) },
            controlsEnabled = audiobookPhase != AudiobookPhase.LOADING && audiobookPhase != AudiobookPhase.PROBLEM,
            message = when {
                audiobookPhase == AudiobookPhase.PROBLEM && problem != null ->
                    stringResource(Res.string.audiobook_problem, stringResource(problem.label()))
                audiobookPhase == AudiobookPhase.LOADING -> stringResource(Res.string.audiobook_loading)
                audiobookPhase == AudiobookPhase.ENDED -> stringResource(Res.string.audiobook_ended)
                audio.audiobookState.doubtful -> stringResource(Res.string.audiobook_doubtful, audio.audiobookState.matched, audio.audiobookState.total)
                else -> null
            },
            messageAction = if (needsFiles) stringResource(Res.string.audiobook_change) else null,
            onMessageAction = {
                overlays.openedFromMenu = false
                overlays.audiobookStep = AudiobookStep.INTRO
            },
            previousDescription = stringResource(Res.string.audiobook_previous),
            nextDescription = stringResource(Res.string.audiobook_next),
            closeDescription = stringResource(Res.string.audiobook_close),
        )
    }
    // Over the bar, not in it: the book keeps its size when the button comes and goes. Above
    // ttu's 32 px footer (page counter) too, which sits just over the bar.
    val following = readAloudBarShown && audio.readAloudState.detached || audiobookBarShown && audio.audiobookState.detached
    val followScale = motionSpatialFast<Float>()
    AnimatedVisibility(
        visible = following,
        enter = if (motion) scaleIn(followScale, initialScale = 0.85f) + fadeIn(barFade) else EnterTransition.None,
        exit = if (motion) scaleOut(followScale, targetScale = 0.85f) + fadeOut(barFade) else ExitTransition.None,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)
                    .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            )
            .padding(end = 12.dp, bottom = readAloudBarHeight + FOOTER_HEIGHT + 8.dp),
    ) {
        FollowButton(
            onClick = {
                audio.readAloud.follow()
                audio.audiobook.controller.follow()
            },
        )
    }
}

/** Android's text-to-speech settings, where a Japanese voice is installed; the main settings if there are none. */
private fun openVoiceSettings(context: Context) {
    val tts = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(tts)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // No settings app: nothing more to offer.
        }
    }
}

/** Calls [tick] every [intervalMs] while [state] reports running, following the flow directly. */
internal suspend fun tickAudiobookWhileRunning(
    state: Flow<AudiobookState>,
    tick: () -> Unit,
    intervalMs: Long = AUDIOBOOK_TICK_MS,
) {
    state
        .map { it.running }
        .distinctUntilChanged()
        .collectLatest { running ->
            while (running) {
                tick()
                delay(intervalMs)
            }
        }
}

/** How often the audiobook checks where the audio is, in milliseconds. */
private const val AUDIOBOOK_TICK_MS = 200L
