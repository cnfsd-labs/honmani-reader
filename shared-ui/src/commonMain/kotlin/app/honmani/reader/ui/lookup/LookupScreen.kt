package app.honmani.reader.ui.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_clear
import app.honmani.reader.sharedui.resources.lookup_from_here
import app.honmani.reader.sharedui.resources.lookup_search_hint
import app.honmani.reader.ui.anki.rememberCardAccess
import app.honmani.reader.ui.anki.rememberAnkiEnabled
import app.honmani.reader.ui.anki.showAnkiResult
import app.honmani.reader.ui.anki.showVoiceProblem
import app.honmani.reader.ui.dismissOnTap
import app.honmani.reader.ui.keepTaps
import app.honmani.reader.ui.reader.LookupPanel
import app.honmani.reader.ui.reader.PanelUndo
import app.honmani.reader.ui.reader.ReaderViewModel
import app.honmani.reader.ui.reader.TapLookup
import app.honmani.reader.ui.theme.CollectHaptics
import app.honmani.reader.ui.theme.CollectSounds
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.stringResource

/**
 * A search field over the screen, the text's characters to tap (a lookup starts at the one
 * tapped, as in a book) and the lookup panel below. Lookups run on search or a tap only, not
 * while typing: each one is saved to Words, and half-typed words don't belong there.
 */
@Composable
fun LookupScreen(
    initialText: String,
    onDone: () -> Unit,
    onOpenDictionaries: () -> Unit = onDone,
    /** A peek at a word: the lookup is not recorded, as in a dictionary search. */
    preview: Boolean = false,
    viewModel: ReaderViewModel = viewModel(factory = if (preview) ReaderViewModel.searchFactory(LocalHonmaniContainer.current) else ReaderViewModel.factory(LocalHonmaniContainer.current)),
) {
    var query by rememberSaveable { mutableStateOf(initialText) }
    // The text looked up and where in it; -1 before the first lookup.
    var looked by rememberSaveable { mutableStateOf(initialText) }
    var start by rememberSaveable { mutableIntStateOf(-1) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }

    fun lookUp(text: String, at: Int) {
        if (text.isBlank()) return
        looked = text
        start = at
        keyboard?.hide()
        viewModel.onTap(lookupAt(text, at))
    }

    LaunchedEffect(Unit) {
        if (initialText.isNotEmpty()) {
            if (start < 0) lookUp(initialText, 0)
        } else if (start < 0) {
            focus.requestFocus()
        }
    }
    PlatformBackHandler { if (!viewModel.back()) onDone() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = SCRIM_ALPHA))
            .imePadding(),
    ) {
        Surface(
            shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
            tonalElevation = 3.dp,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .windowInsetsPadding(
                        WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)
                            .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    textStyle = LocalTextStyle.current.ja(),
                    placeholder = { Text(stringResource(Res.string.lookup_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = {
                                query = ""
                                focus.requestFocus()
                            }) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(Res.string.action_clear))
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { lookUp(query.trim(), 0) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                if (start >= 0 && looked.length > 1) {
                    TextCharacters(looked, selected = start, onTap = { lookUp(looked, it) })
                }
            }
        }
        LookupPanelArea(
            viewModel, preview, onDone, onOpenDictionaries,
            // A tap beside the panel closes the lookup, as one beside a dialog does.
            dismissBeside = true,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * The lookup panel at the bottom of the space, with its messages, sounds and undo.
 * [dismissBeside]: a tap beside the panel closes it; else such taps reach what is behind.
 */
@Composable
internal fun LookupPanelArea(
    viewModel: ReaderViewModel,
    preview: Boolean,
    onClose: () -> Unit,
    onOpenDictionaries: () -> Unit,
    dismissBeside: Boolean,
    modifier: Modifier = Modifier,
) {
    val messages = rememberMessages()
    val panel by viewModel.panel.collectAsStateWithLifecycle()
    val anki = rememberCardAccess()
    val ankiEnabled = rememberAnkiEnabled()
    LaunchedEffect(viewModel) {
        viewModel.ankiResults.collect { (expression, result) -> showAnkiResult(messages, expression, result) }
    }
    CollectHaptics(viewModel.haptics)
    CollectSounds(viewModel.sounds)
    LaunchedEffect(viewModel) {
        viewModel.voiceProblems.collect { showVoiceProblem(messages, it) }
    }
    val undoSnackbar = remember { SnackbarHostState() }
    PanelUndo(viewModel, undoSnackbar)
    BoxWithConstraints(modifier.fillMaxWidth().then(if (dismissBeside) Modifier.dismissOnTap(onClose) else Modifier)) {
        val state = panel
        if (state != null) {
            LookupPanel(
                state = state,
                onClose = onClose,
                onAddToAnki = { group -> anki.whenReady { viewModel.addToAnki(group) } },
                showAnki = ankiEnabled,
                onSetStarred = viewModel::setStarred,
                onSetFurigana = viewModel::setFurigana,
                onSetMeaning = viewModel::setMeaning,
                onSetIgnored = viewModel::setIgnored,
                onMarkLearned = viewModel::markLearned,
                onListen = viewModel::listen,
                onLookupWord = viewModel::lookupWord,
                onShowKanji = viewModel::showKanji,
                onBack = { viewModel.back() },
                onReadSentence = viewModel::readSentence,
                onLearn = if (preview) viewModel::learn else null,
                onRemove = if (preview) viewModel::removeWord else null,
                onShorterMatch = { viewModel.changeMatch(longer = false) },
                onLongerMatch = { viewModel.changeMatch(longer = true) },
                onOpenDictionaries = onOpenDictionaries,
                availableHeight = maxHeight,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .keepTaps(),
            )
        }
        SnackbarHost(undoSnackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

/** The looked-up text, one tappable character each, scrolling sideways; [selected] is marked. */
@Composable
private fun TextCharacters(text: String, selected: Int, onTap: (Int) -> Unit) {
    val description = stringResource(Res.string.lookup_from_here)
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        var index = 0
        while (index < text.length) {
            val at = index
            val character = String(Character.toChars(text.codePointAt(at)))
            index += character.length
            if (character.isBlank()) continue
            val isSelected = at == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = CHARACTER_TOUCH_SIZE, minHeight = CHARACTER_TOUCH_SIZE)
                    .clickable(role = Role.Button) { onTap(at) }
                    .semantics { contentDescription = "$character, $description" }
                    .padding((CHARACTER_TOUCH_SIZE - CHARACTER_SIZE) / 2)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        RoundedCornerShape(8.dp),
                    ),
            ) {
                Text(
                    character,
                    style = MaterialTheme.typography.titleLarge.ja(),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** A lookup of [text] from [at] on, like a tap there in a book: the text is its sentence. */
fun lookupAt(text: String, at: Int): TapLookup {
    val from = at.coerceIn(0, text.length)
    return TapLookup(
        text = text.substring(from).take(SCAN_LENGTH),
        sentence = text,
        sentenceOffset = from,
    )
}

/** The reader's scan length: characters from the tapped one that a lookup tries. */
private const val SCAN_LENGTH = 20
private const val SCRIM_ALPHA = 0.32f
private val CHARACTER_SIZE = 44.dp

/** Each character takes touches over a full touch target; its mark stays [CHARACTER_SIZE]. */
private val CHARACTER_TOUCH_SIZE = 48.dp
