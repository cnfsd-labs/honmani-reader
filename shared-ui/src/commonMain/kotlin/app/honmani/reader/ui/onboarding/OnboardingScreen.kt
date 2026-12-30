package app.honmani.reader.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.dictionary.CatalogDictionary
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.data.dictionary.ImportStatus
import app.honmani.reader.data.library.SampleBook
import app.honmani.reader.sharedui.ocr.bytesToMbInt
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.download_failed_no_space
import app.honmani.reader.sharedui.resources.download_failed_offline
import app.honmani.reader.sharedui.resources.download_failed_other
import app.honmani.reader.sharedui.resources.download_failed_server
import app.honmani.reader.sharedui.resources.ic_bubble_outline
import app.honmani.reader.sharedui.resources.ic_download
import app.honmani.reader.sharedui.resources.ic_folder
import app.honmani.reader.sharedui.resources.ic_launcher_art
import app.honmani.reader.sharedui.resources.ic_open_book
import app.honmani.reader.sharedui.resources.onboarding_add_book
import app.honmani.reader.sharedui.resources.onboarding_add_manga
import app.honmani.reader.sharedui.resources.onboarding_add_server
import app.honmani.reader.sharedui.resources.onboarding_book_message
import app.honmani.reader.sharedui.resources.onboarding_book_title
import app.honmani.reader.sharedui.resources.onboarding_definitions_in
import app.honmani.reader.sharedui.resources.onboarding_dictionaries_title
import app.honmani.reader.sharedui.resources.onboarding_download
import app.honmani.reader.sharedui.resources.onboarding_downloading
import app.honmani.reader.sharedui.resources.onboarding_downloading_hint
import app.honmani.reader.sharedui.resources.onboarding_downloading_hint_desktop
import app.honmani.reader.sharedui.resources.onboarding_english
import app.honmani.reader.sharedui.resources.onboarding_failed_skip
import app.honmani.reader.sharedui.resources.onboarding_free_books
import app.honmani.reader.sharedui.resources.onboarding_get_dictionaries
import app.honmani.reader.sharedui.resources.onboarding_japanese
import app.honmani.reader.sharedui.resources.onboarding_message
import app.honmani.reader.sharedui.resources.onboarding_next
import app.honmani.reader.sharedui.resources.onboarding_no_dictionaries
import app.honmani.reader.sharedui.resources.onboarding_pack_english
import app.honmani.reader.sharedui.resources.onboarding_pack_japanese
import app.honmani.reader.sharedui.resources.onboarding_preview_gloss_en
import app.honmani.reader.sharedui.resources.onboarding_preview_gloss_ja
import app.honmani.reader.sharedui.resources.onboarding_preview_prefix
import app.honmani.reader.sharedui.resources.onboarding_preview_reading
import app.honmani.reader.sharedui.resources.onboarding_preview_suffix
import app.honmani.reader.sharedui.resources.onboarding_preview_word
import app.honmani.reader.sharedui.resources.onboarding_ready
import app.honmani.reader.sharedui.resources.onboarding_recordings
import app.honmani.reader.sharedui.resources.onboarding_retry
import app.honmani.reader.sharedui.resources.onboarding_sample
import app.honmani.reader.sharedui.resources.onboarding_sample_longer
import app.honmani.reader.sharedui.resources.onboarding_skip
import app.honmani.reader.sharedui.resources.onboarding_skip_dictionaries
import app.honmani.reader.sharedui.resources.onboarding_step
import app.honmani.reader.sharedui.resources.onboarding_title
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.dictionaries.CatalogItem
import app.honmani.reader.ui.dictionaries.DictionariesUiState
import app.honmani.reader.ui.dictionaries.DictionariesViewModel
import app.honmani.reader.ui.rememberWithNotifications
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionLinearProgress
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Where the one-tap dictionary download stands. */
sealed interface StarterPackState {
    data object NotStarted : StarterPackState

    /**
     * [fraction] is how far the whole pack is (0 to 1), or null while the running step reports
     * nothing yet (the bar is then indeterminate).
     */
    data class Downloading(val installed: Int, val total: Int, val fraction: Float? = null) : StarterPackState

    data object Ready : StarterPackState

    data class Failed(val reason: FailureReason = FailureReason.OTHER) : StarterPackState

    companion object {
        /** The pack's state from the Dictionaries screen's state; [started] once requested. */
        fun of(pack: List<CatalogDictionary>, state: DictionariesUiState, started: Boolean): StarterPackState {
            val loaded = state as? DictionariesUiState.Loaded ?: return NotStarted
            val items = loaded.catalog.filter { it.dictionary in pack }
            val installed = items.count { it.state == CatalogItem.State.INSTALLED }
            val downloading = Downloading(installed, pack.size, fractionOf(installed, pack.size, loaded.imports))
            val packIds = pack.map { it.id }.toSet()
            val packFailure = loaded.imports.filterIsInstance<ImportStatus.Failed>().firstOrNull { it.dictionaryId in packIds }
            return when {
                installed == pack.size -> Ready
                // Failed only once nothing is left running; also catches a pack still running after swipe-away.
                items.any { it.state == CatalogItem.State.IN_PROGRESS } -> downloading
                !started -> NotStarted
                // Only the pack's own downloads: a failed import of a file or an update is not the pack's.
                packFailure != null -> Failed(packFailure.reason)
                // Requested before the process was stopped: still on its way only while queued or running.
                loaded.imports.any { it is ImportStatus.Queued || it is ImportStatus.Running } -> downloading
                else -> NotStarted
            }
        }

        /**
         * Which starter pack (Japanese vs English) currently has a unique dictionary downloading,
         * or null when neither does (used to restore the language choice after a swipe-away).
         */
        fun activePackJapanese(state: DictionariesUiState): Boolean? {
            val loaded = state as? DictionariesUiState.Loaded ?: return null
            val inProgress = loaded.catalog
                .filter { it.state == CatalogItem.State.IN_PROGRESS }
                .mapTo(HashSet()) { it.dictionary.id }
            if (inProgress.isEmpty()) return null
            val enIds = DictionaryCatalog.starterPack(false).mapTo(HashSet()) { it.id }
            val jaIds = DictionaryCatalog.starterPack(true).mapTo(HashSet()) { it.id }
            return when {
                inProgress.any { it in jaIds && it !in enIds } -> true
                inProgress.any { it in enIds && it !in jaIds } -> false
                else -> null
            }
        }

        /**
         * The pack's progress from the running import: its download is the first half of a step,
         * writing it to the database the second. Null when nothing reports a size yet.
         */
        fun fractionOf(installed: Int, total: Int, imports: List<ImportStatus>): Float? {
            val running = imports.filterIsInstance<ImportStatus.Running>().firstOrNull() ?: return null
            val download = running.download
            val progress = running.progress
            val step = when {
                download != null && download.bytesTotal > 0 ->
                    0.5f * (download.bytesDone.toFloat() / download.bytesTotal).coerceIn(0f, 1f)
                download != null -> return null
                // All of the file is read; putting its words in order takes up to a minute more and reports nothing.
                progress != null && progress.percent >= 100 -> return null
                progress != null -> 0.5f + 0.5f * (progress.percent / 100f).coerceIn(0f, 1f)
                else -> return null
            }
            return ((installed + step) / total).coerceIn(0f, 1f)
        }

        /** The 1-based number of the dictionary being fetched, never past the pack's size. */
        fun stepShown(downloading: Downloading): Int = (downloading.installed + 1).coerceAtMost(downloading.total)

        /**
         * Whether any dictionary is being downloaded right now (queued or running): the lookup panel
         * and the search say so instead of "no dictionary installed".
         */
        fun isDownloading(state: DictionariesUiState): Boolean {
            val loaded = state as? DictionariesUiState.Loaded ?: return false
            return loaded.catalog.any { it.state == CatalogItem.State.IN_PROGRESS }
        }

        /**
         * The first failed download of a starter pack (either language) whose dictionary is still
         * missing, for a notice after the first-start screen is gone; null if there is none.
         */
        fun failedDownload(state: DictionariesUiState): ImportStatus.Failed? {
            val loaded = state as? DictionariesUiState.Loaded ?: return null
            val ids = (DictionaryCatalog.starterPack(false) + DictionaryCatalog.starterPack(true)).map { it.id }.toSet()
            val installed = loaded.catalog.filter { it.state == CatalogItem.State.INSTALLED }.map { it.dictionary.id }.toSet()
            return loaded.imports.filterIsInstance<ImportStatus.Failed>()
                .firstOrNull { it.dictionaryId != null && it.dictionaryId in ids && it.dictionaryId !in installed }
        }
    }
}

/** The sentence for why a download failed, as a string resource. */
fun FailureReason.messageRes(): StringResource = when (this) {
    FailureReason.OFFLINE -> Res.string.download_failed_offline
    FailureReason.SERVER -> Res.string.download_failed_server
    FailureReason.NO_SPACE -> Res.string.download_failed_no_space
    FailureReason.OTHER -> Res.string.download_failed_other
}

/** The two steps of the first start, one screen each. */
enum class OnboardingPage {
    DICTIONARIES,
    BOOK,
    ;

    /** After "Download", "Skip" or "Next" on the dictionaries step: on to the book. */
    fun next(): OnboardingPage = BOOK

    /** Back from this step, or null when back should leave the first start as before. */
    fun back(): OnboardingPage? = if (this == BOOK) DICTIONARIES else null
}

/**
 * The first-start screen in two steps: dictionaries with one tap, then a first book (the sample,
 * a file on the phone, or a book server). The download goes on during the second step, so the
 * sample can be opened meanwhile. Shown once; skipping it leaves everything in the tabs.
 */
@Composable
fun OnboardingScreen(
    onTrySample: (SampleBook) -> Unit,
    onAddBook: () -> Unit,
    onFreeBooks: () -> Unit,
    onAddServer: () -> Unit,
    onAddManga: () -> Unit,
    onSkip: () -> Unit,
    dictionaries: DictionariesViewModel = viewModel(factory = DictionariesViewModel.factory(LocalHonmaniContainer.current)),
) {
    val dictionariesState by dictionaries.uiState.collectAsStateWithLifecycle()
    var japanese by rememberSaveable { mutableStateOf(false) }
    var started by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(OnboardingPage.DICTIONARIES) }
    val effectiveJapanese = StarterPackState.activePackJapanese(dictionariesState) ?: japanese
    val pack = DictionaryCatalog.starterPack(effectiveJapanese)
    val withNotifications = rememberWithNotifications()
    val container = LocalHonmaniContainer.current
    val spoken by container.wordRecordings.isInstalled.collectAsStateWithLifecycle()
    // Larger than the dictionaries: the reader's choice.
    var recordings by rememberSaveable { mutableStateOf(false) }
    val download = {
        dictionaries.dismissFailures()
        // Marked started and advanced only when the downloads are queued: the permission question
        // can outlive the activity, and advancing early would flash "No dictionaries yet" behind it.
        withNotifications {
            started = true
            pack.forEach(dictionaries::download)
            // Unticked, the offer still comes at the first word the device's voice says.
            if (recordings && !spoken) container.answerRecordings(download = true)
            page = page.next()
        }
    }
    PlatformBackHandler(enabled = page.back() != null) { page.back()?.let { page = it } }
    OnboardingContent(
        page = page,
        japanese = effectiveJapanese,
        onJapaneseChange = { japanese = it },
        sizeMb = pack.sumOf { it.sizeMb },
        recordingsMb = if (spoken) null else bytesToMbInt(container.wordRecordings.sizeBytes),
        recordings = recordings,
        onRecordingsChange = { recordings = it },
        pack = StarterPackState.of(pack, dictionariesState, started),
        onDownload = download,
        onRetry = { dictionaries.retryFailed(pack) },
        onSkipDictionaries = { page = page.next() },
        onBackToDictionaries = { page.back()?.let { page = it } },
        onTrySample = onTrySample,
        onAddBook = onAddBook,
        onFreeBooks = onFreeBooks,
        onAddServer = onAddServer,
        onAddManga = onAddManga,
        onSkip = onSkip,
    )
}

@Composable
private fun OnboardingContent(
    page: OnboardingPage,
    japanese: Boolean,
    onJapaneseChange: (Boolean) -> Unit,
    sizeMb: Int,
    recordingsMb: Int?,
    recordings: Boolean,
    onRecordingsChange: (Boolean) -> Unit,
    pack: StarterPackState,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    onSkipDictionaries: () -> Unit,
    onBackToDictionaries: () -> Unit,
    onTrySample: (SampleBook) -> Unit,
    onAddBook: () -> Unit,
    onFreeBooks: () -> Unit,
    onAddServer: () -> Unit,
    onAddManga: () -> Unit,
    onSkip: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().welcomeGlow(MaterialTheme.colorScheme.primary)) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                // The launcher icon's artwork, in a launcher-like rounded square. The art is an
                // adaptive-icon layer (108 dp) of which launchers show the middle 72 dp, so it is
                // scaled by 108 / 72 to look the same size as on the home screen.
                Image(
                    painter = painterResource(Res.drawable.ic_launcher_art),
                    contentDescription = null,
                    modifier = Modifier
                        // Smaller on the second step, whose choices need the room.
                        .size(if (page == OnboardingPage.BOOK) 56.dp else 84.dp)
                        .clip(RoundedCornerShape(if (page == OnboardingPage.BOOK) 15.dp else 22.dp))
                        .graphicsLayer {
                            scaleX = ADAPTIVE_ICON_ZOOM
                            scaleY = ADAPTIVE_ICON_ZOOM
                        },
                )
                Text(
                    stringResource(Res.string.onboarding_title),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
                if (page != OnboardingPage.BOOK) {
                    Text(
                        stringResource(Res.string.onboarding_message),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val motion = LocalMotionEnabled.current
                val slideSpec = motionSpatial<IntOffset>()
                val fadeSpec = motionEffects<Float>()
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        if (!motion) {
                            EnterTransition.None togetherWith ExitTransition.None using null
                        } else {
                            (slideInHorizontally(slideSpec) { if (forward) it / 4 else -it / 4 } + fadeIn(fadeSpec)) togetherWith
                                (slideOutHorizontally(slideSpec) { if (forward) -it / 4 else it / 4 } + fadeOut(fadeSpec))
                        }
                    },
                    label = "onboarding page",
                ) { shown ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        when (shown) {
                            OnboardingPage.DICTIONARIES -> {
                                LookupPreviewCard(japanese = japanese)
                                DictionariesStep(
                                    japanese = japanese,
                                    onJapaneseChange = onJapaneseChange,
                                    sizeMb = sizeMb,
                                    recordingsMb = recordingsMb,
                                    recordings = recordings,
                                    onRecordingsChange = onRecordingsChange,
                                    pack = pack,
                                    onDownload = onDownload,
                                    onRetry = onRetry,
                                    onNext = onSkipDictionaries,
                                )
                            }
                            OnboardingPage.BOOK -> BookStep(
                                pack = pack,
                                onRetry = onRetry,
                                onGetDictionaries = onBackToDictionaries,
                                onTrySample = onTrySample,
                                onAddBook = onAddBook,
                                onFreeBooks = onFreeBooks,
                                onAddServer = onAddServer,
                                onAddManga = onAddManga,
                                onSkip = onSkip,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictionariesStep(
    japanese: Boolean,
    onJapaneseChange: (Boolean) -> Unit,
    sizeMb: Int,
    /** The size of the recordings by native speakers; null once they are here. */
    recordingsMb: Int?,
    recordings: Boolean,
    onRecordingsChange: (Boolean) -> Unit,
    pack: StarterPackState,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    onNext: () -> Unit,
) {
    Step(number = 1, title = stringResource(Res.string.onboarding_dictionaries_title)) {
        // Which language the definitions come in; the chips wrap under each other at large font sizes.
        Text(stringResource(Res.string.onboarding_definitions_in), style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.selectableGroup(),
        ) {
            val enabled = pack == StarterPackState.NotStarted
            val chipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
            )
            FilterChip(
                selected = !japanese,
                onClick = { onJapaneseChange(false) },
                label = { Text(stringResource(Res.string.onboarding_english)) },
                leadingIcon = if (!japanese) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
                colors = chipColors,
                enabled = enabled,
            )
            FilterChip(
                selected = japanese,
                onClick = { onJapaneseChange(true) },
                label = { Text(stringResource(Res.string.onboarding_japanese)) },
                leadingIcon = if (japanese) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
                colors = chipColors,
                enabled = enabled,
            )
        }
        Text(
            stringResource(if (japanese) Res.string.onboarding_pack_japanese else Res.string.onboarding_pack_english, sizeMb),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (pack == StarterPackState.NotStarted && recordingsMb != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().toggleable(recordings, role = Role.Checkbox, onValueChange = onRecordingsChange),
            ) {
                Checkbox(recordings, onCheckedChange = null)
                Text(
                    stringResource(Res.string.onboarding_recordings, recordingsMb),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 12.dp).padding(vertical = 8.dp),
                )
            }
        }
        if (pack == StarterPackState.NotStarted) {
            Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.onboarding_download))
            }
        } else {
            // Back here after the download started: how it stands, and on to the book.
            PackStatus(pack, onRetry)
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.onboarding_next))
            }
        }
    }
    if (pack == StarterPackState.NotStarted) {
        TextButton(onClick = onNext) { Text(stringResource(Res.string.onboarding_skip_dictionaries)) }
    }
}

@Composable
private fun BookStep(
    pack: StarterPackState,
    onRetry: () -> Unit,
    onGetDictionaries: () -> Unit,
    onTrySample: (SampleBook) -> Unit,
    onAddBook: () -> Unit,
    onFreeBooks: () -> Unit,
    onAddServer: () -> Unit,
    onAddManga: () -> Unit,
    onSkip: () -> Unit,
) {
    // The download comes first: it was just asked for, and it says to keep the app open. A failed one too: it is why
    // tapping a word will not work, and the retry must not wait below the books.
    val first = pack != StarterPackState.NotStarted
    if (first) DictionariesCard(pack, onRetry, onGetDictionaries)
    Step(number = 2, title = stringResource(Res.string.onboarding_book_title)) {
        Text(stringResource(Res.string.onboarding_book_message), style = MaterialTheme.typography.bodyMedium.ja())
        Button(onClick = { onTrySample(SampleBook.FIRST) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.onboarding_sample))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SecondaryBookOption(Res.drawable.ic_open_book, stringResource(Res.string.onboarding_sample_longer), { onTrySample(SampleBook.LONGER) })
            SecondaryBookOption(Res.drawable.ic_download, stringResource(Res.string.onboarding_free_books), onFreeBooks)
            SecondaryBookOption(Res.drawable.ic_folder, stringResource(Res.string.onboarding_add_book), onAddBook)
            SecondaryBookOption(Res.drawable.ic_bubble_outline, stringResource(Res.string.onboarding_add_manga), onAddManga)
            SecondaryBookOption(Res.drawable.ic_download, stringResource(Res.string.onboarding_add_server), onAddServer)
        }
    }
    if (!first) DictionariesCard(pack, onRetry, onGetDictionaries)
    TextButton(onClick = onSkip) { Text(stringResource(Res.string.onboarding_skip)) }
}

/**
 * The dictionaries next to the book step: the download as it goes on, or a way back to step 1 when
 * they were skipped.
 */
@Composable
private fun DictionariesCard(pack: StarterPackState, onRetry: () -> Unit, onGetDictionaries: () -> Unit) {
    val eInk = LocalEInk.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (pack == StarterPackState.NotStarted) {
                Text(
                    stringResource(Res.string.onboarding_no_dictionaries),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onGetDictionaries, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.onboarding_get_dictionaries))
                }
            } else {
                PackStatus(pack, onRetry)
            }
        }
    }
}

/**
 * The starter pack's download once started: progress, done, or failed with a retry. What changes
 * state (the dictionary being fetched, done, failed) is a polite live region, so TalkBack says it
 * without the user having to look; the moving bar is outside it.
 */
@Composable
private fun PackStatus(pack: StarterPackState, onRetry: () -> Unit) {
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when (pack) {
        StarterPackState.NotStarted -> Unit
        is StarterPackState.Downloading -> {
            val fraction = pack.fraction
            if (fraction != null) {
                ProgressBar(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            } else if (LocalMotionEnabled.current) {
                MotionLinearProgress(modifier = Modifier.fillMaxWidth())
            } else {
                // No moving bar without animations: the finished dictionaries so far.
                ProgressBar(progress = { pack.installed.toFloat() / pack.total }, modifier = Modifier.fillMaxWidth())
            }
            Text(
                stringResource(Res.string.onboarding_downloading, StarterPackState.stepShown(pack), pack.total),
                style = MaterialTheme.typography.bodyMedium,
                modifier = live,
            )
            Text(
                stringResource(if (LocalPlatformActions.current.isDesktop) Res.string.onboarding_downloading_hint_desktop else Res.string.onboarding_downloading_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StarterPackState.Ready -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = live,
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(Res.string.onboarding_ready))
        }
        is StarterPackState.Failed -> {
            Column(modifier = live, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(pack.reason.messageRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    stringResource(Res.string.onboarding_failed_skip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.onboarding_retry))
            }
        }
    }
}

/**
 * A compact static illustration of Honmani's core tap-to-lookup interaction, matching the chosen
 * dictionary language so the reader sees immediately what the starter pack unlocks.
 */
@Composable
private fun LookupPreviewCard(japanese: Boolean) {
    val eInk = LocalEInk.current
    val highlight = if (eInk) {
        SpanStyle(
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            background = MaterialTheme.colorScheme.primary,
        )
    } else {
        SpanStyle(
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Bold,
            background = MaterialTheme.colorScheme.primaryContainer,
        )
    }
    val sentence = buildAnnotatedString {
        append(stringResource(Res.string.onboarding_preview_prefix))
        withStyle(highlight) { append(stringResource(Res.string.onboarding_preview_word)) }
        append(stringResource(Res.string.onboarding_preview_suffix))
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = sentence,
                style = MaterialTheme.typography.titleMedium.ja(),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            HorizontalDivider(
                color = if (eInk) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.onboarding_preview_word),
                    style = MaterialTheme.typography.titleMedium.ja(),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    text = stringResource(Res.string.onboarding_preview_reading),
                    style = MaterialTheme.typography.bodySmall.ja(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            Text(
                text = stringResource(
                    if (japanese) Res.string.onboarding_preview_gloss_ja else Res.string.onboarding_preview_gloss_en,
                ),
                style = MaterialTheme.typography.bodyMedium.ja(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SecondaryBookOption(icon: DrawableResource, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * A soft glow of [color] behind the icon that drifts and breathes slowly, like the glow at the
 * top of the icon. Still when the phone's animations are off, omitted on E-ink screens.
 */
@Composable
private fun Modifier.welcomeGlow(color: Color): Modifier {
    if (LocalEInk.current) return this
    val animate = LocalMotionEnabled.current
    // Read only while drawing, so the glow redraws without recomposing the screen.
    val phase: State<Float> = if (animate) {
        rememberInfiniteTransition(label = "welcome glow").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(GLOW_PERIOD_MS, easing = LinearEasing)),
            label = "welcome glow phase",
        )
    } else {
        remember { mutableFloatStateOf(0.25f) }
    }
    return drawBehind {
        val angle = phase.value * 2 * PI.toFloat()
        val center = Offset(
            x = size.width * (0.5f + 0.08f * sin(angle)),
            y = 140.dp.toPx() + 24.dp.toPx() * cos(angle),
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(color.copy(alpha = 0.30f + 0.10f * sin(2 * angle)), color.copy(alpha = 0f)),
                center = center,
                radius = size.width * 0.85f,
            ),
        )
    }
}

@Composable
private fun Step(number: Int, title: String, content: @Composable () -> Unit) {
    val eInk = LocalEInk.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(Res.string.onboarding_step, number, title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}


/** An adaptive-icon layer is 108 dp; launchers show its middle 72 dp. */
private const val ADAPTIVE_ICON_ZOOM = 108f / 72f

/** One slow drift of the welcome glow. */
private const val GLOW_PERIOD_MS = 12_000
