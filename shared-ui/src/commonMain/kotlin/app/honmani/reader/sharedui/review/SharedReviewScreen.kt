package app.honmani.reader.sharedui.review

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.review.CardWithWord
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.ReviewSession
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.review_done_empty
import app.honmani.reader.sharedui.resources.review_done_title
import app.honmani.reader.sharedui.resources.review_shortcuts_hint
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Shared FSRS review session screen with full desktop keyboard shortcuts:
 * - `Space` / `Enter`: reveal answer
 * - `1`: Forgot (Again)
 * - `2`: Got it (Good)
 * - `R`: replay audio
 * - `Esc`: close review screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedReviewScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    val showSentence by container.reviewSettings.showSentence.collectAsState()
    val showSpeakers by container.reviewSettings.speakers.collectAsState()

    val session = remember(container) {
        ReviewSession(
            reviews = container.reviewRepository,
            words = container.wordRepository,
            newPerDay = container.reviewSettings.newPerDay.value,
            knownAfterDays = container.reviewSettings.knownAfterDays.value,
            reviewsPerDay = container.reviewSettings.reviewsPerDay.value,
        )
    }

    var loading by remember { mutableStateOf(true) }
    var currentCard by remember { mutableStateOf<CardWithWord?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }

    PlatformBackHandler(enabled = true, onBack = onClose)

    LaunchedEffect(session) {
        withContext(Dispatchers.IO) { session.start() }
        currentCard = session.current
        revealed = false
        loading = false
        revision++
    }

    // Again after each card: a clicked button is gone then, and the keys with its focus.
    LaunchedEffect(loading, revealed, revision) {
        if (!loading) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    fun speakCurrent() {
        val word = currentCard?.word ?: return
        container.speakWord(word.expression, word.reading)
    }

    /** One at a time: a second key press would grade the next card, unseen. */
    fun change(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            // Saved even if the screen is closed right after the key press.
            withContext(Dispatchers.IO + NonCancellable) { action() }
            currentCard = session.current
            revealed = false
            revision++
            busy = false
        }
    }

    fun gradeCurrent(grade: Grade) {
        if (currentCard == null) return
        change {
            session.answer(grade)
            container.uiSounds.play(if (session.current == null) UiSound.SESSION_DONE else if (grade == Grade.AGAIN) UiSound.FORGOT else UiSound.GOT_IT)
        }
    }

    fun undoLast() {
        if (session.canUndo) change { session.undo() }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Escape -> {
                        onClose()
                        true
                    }
                    Key.Spacebar, Key.Enter, Key.NumPadEnter -> {
                        if (currentCard != null && !revealed) {
                            revealed = true
                            true
                        } else {
                            false
                        }
                    }
                    Key.One, Key.NumPad1 -> {
                        if (currentCard != null && revealed) {
                            gradeCurrent(Grade.AGAIN)
                            true
                        } else {
                            false
                        }
                    }
                    Key.Two, Key.NumPad2 -> {
                        if (currentCard != null && revealed) {
                            gradeCurrent(Grade.GOOD)
                            true
                        } else {
                            false
                        }
                    }
                    Key.R -> {
                        if (currentCard != null) {
                            speakCurrent()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            },
        topBar = {
            TopAppBar(
                title = { Text("Review") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
                        )
                    }
                },
                actions = {
                    if (revision >= 0 && session.canUndo) {
                        IconButton(onClick = ::undoLast) {
                            Icon(Icons.Default.Refresh, contentDescription = "Undo")
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (loading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                MotionSpinner()
            }
            return@Scaffold
        }

        val item = currentCard
        val total = session.done + session.remaining
        val fraction = if (total > 0) session.done.toFloat() / total else 1f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${session.done} / $total",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(16.dp))

            if (item == null) {
                // Session complete summary
                Card(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(Res.string.review_done_title), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = if (total == 0) {
                                stringResource(Res.string.review_done_empty)
                            } else {
                                "Remembered: ${session.remembered} · Forgot: ${session.forgotten}"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                        val newlyKnown = session.newlyKnown
                        if (newlyKnown.isNotEmpty()) {
                            Text(
                                text = "Newly known: ${newlyKnown.joinToString("、")}",
                                style = MaterialTheme.typography.bodyMedium.ja(),
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Button(onClick = onClose) { Text("Done") }
                    }
                }
            } else {
                val word = item.word
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    // Centred while it fits; a long entry scrolls.
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .weight(1f)
                            .wrapContentHeight()
                            .verticalScroll(remember(item.word.id) { ScrollState(0) })
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = word.expression,
                            style = MaterialTheme.typography.displaySmall.ja(),
                            textAlign = TextAlign.Center,
                        )

                        if (showSentence && word.lastSentence.isNotBlank()) {
                            Spacer(Modifier.height(16.dp))
                            HighlightedReviewSentence(
                                sentence = word.lastSentence,
                                start = word.lastSurfaceStart,
                                end = word.lastSurfaceEnd,
                            )
                        }

                        if (showSpeakers) {
                            Spacer(Modifier.height(12.dp))
                            IconButton(onClick = ::speakCurrent) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_listen),
                                    contentDescription = "Play audio",
                                )
                            }
                        }

                        if (revealed) {
                            Spacer(Modifier.height(16.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(16.dp))
                            if (word.reading.isNotBlank() && word.reading != word.expression) {
                                Text(
                                    text = word.reading,
                                    style = MaterialTheme.typography.titleLarge.ja(),
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            Text(
                                text = word.gloss,
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                            )
                            if (word.note.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = word.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!revealed) {
                        Button(
                            onClick = { revealed = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Show answer")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { gradeCurrent(Grade.AGAIN) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Forgot (1)")
                        }
                        Button(
                            onClick = { gradeCurrent(Grade.GOOD) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Got it (2)")
                        }
                    }
                }

                if (actions.isDesktop) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(Res.string.review_shortcuts_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (revealed) {
                    TextButton(
                        onClick = {
                            change { session.markKnown() }
                        },
                    ) {
                        Text("Mark as known")
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightedReviewSentence(
    sentence: String,
    start: Int,
    end: Int,
) {
    val primary = MaterialTheme.colorScheme.primary
    val annotated = remember(sentence, start, end, primary) {
        buildAnnotatedString {
            val s = start.coerceIn(0, sentence.length)
            val e = end.coerceIn(s, sentence.length)
            if (s > 0) append(sentence.substring(0, s))
            if (e > s) {
                withStyle(SpanStyle(color = primary, fontWeight = FontWeight.SemiBold)) {
                    append(sentence.substring(s, e))
                }
            }
            if (e < sentence.length) append(sentence.substring(e))
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.titleMedium.ja(),
        textAlign = TextAlign.Center,
    )
}
