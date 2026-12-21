package app.honmani.reader.sharedui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.honmani.reader.anki.AnkiConnect
import app.honmani.reader.data.backup.SyncFolderState
import app.honmani.reader.data.review.ReviewLimit
import app.honmani.reader.data.settings.Accent
import app.honmani.reader.data.settings.AppearanceSettings
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.data.stats.ReadingGoal
import app.honmani.reader.sharedui.ai.AiSettingsSection
import app.honmani.reader.sharedui.dictionaries.SharedDictionariesScreen
import app.honmani.reader.sharedui.ocr.OcrModelsCard
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.reader.SharedReaderSettingsSheet
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.anki_connect_connected
import app.honmani.reader.sharedui.resources.anki_connect_details
import app.honmani.reader.sharedui.resources.anki_connect_test
import app.honmani.reader.sharedui.resources.anki_connect_title
import app.honmani.reader.sharedui.resources.anki_connect_unreachable
import app.honmani.reader.sharedui.resources.nav_settings
import app.honmani.reader.sharedui.resources.settings_manga_folders_add
import app.honmani.reader.sharedui.resources.settings_manga_folders_details
import app.honmani.reader.sharedui.resources.settings_manga_folders_empty
import app.honmani.reader.sharedui.resources.settings_manga_folders_title
import app.honmani.reader.sharedui.resources.settings_mihon_auto_sync_details
import app.honmani.reader.sharedui.resources.settings_mihon_auto_sync_title
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * Shared searchable Settings hub and sub-pages across Android and Windows Desktop.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedSettingsScreen(
    modifier: Modifier = Modifier,
    onOpenReaderSettings: (() -> Unit)? = null,
) {
    var currentPage by rememberSaveable { mutableStateOf(SharedSettingsPage.HUB) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    when (currentPage) {
        SharedSettingsPage.READER_SETTINGS -> {
            SharedReaderSettingsSheet(
                onClose = { currentPage = SharedSettingsPage.HUB },
                modifier = modifier,
            )
            return
        }
        SharedSettingsPage.DICTIONARIES -> {
            SharedDictionariesScreen(
                onBack = { currentPage = SharedSettingsPage.HUB },
                modifier = modifier,
            )
            return
        }
        SharedSettingsPage.ABOUT -> {
            SharedAboutScreen(
                onBack = { currentPage = SharedSettingsPage.HUB },
                modifier = modifier,
            )
            return
        }
        else -> Unit
    }

    PlatformBackHandler(enabled = currentPage != SharedSettingsPage.HUB) {
        currentPage = SharedSettingsPage.HUB
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (currentPage == SharedSettingsPage.HUB) {
                            stringResource(Res.string.nav_settings)
                        } else {
                            currentPage.title
                        },
                    )
                },
                navigationIcon = {
                    if (currentPage != SharedSettingsPage.HUB) {
                        IconButton(onClick = { currentPage = SharedSettingsPage.HUB }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.action_back),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (currentPage) {
            SharedSettingsPage.HUB -> SettingsHubContent(
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onNavigate = { target ->
                    if (target == SharedSettingsPage.READER_SETTINGS && onOpenReaderSettings != null) {
                        onOpenReaderSettings()
                    } else {
                        currentPage = target
                    }
                },
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            SharedSettingsPage.READING -> ReadingSettingsPage(
                onOpenReaderSettings = {
                    if (onOpenReaderSettings != null) onOpenReaderSettings() else currentPage = SharedSettingsPage.READER_SETTINGS
                },
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            SharedSettingsPage.APPEARANCE -> AppearanceSettingsPage(
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            SharedSettingsPage.FLASHCARDS -> FlashcardsSettingsPage(
                onOpenDictionaries = { currentPage = SharedSettingsPage.DICTIONARIES },
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            SharedSettingsPage.OCR_AND_MANGA -> OcrAndMangaSettingsPage(
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            SharedSettingsPage.AI_EXPLAIN -> AiExplainSettingsPage(
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            SharedSettingsPage.BOOKS_AND_SYNC -> BooksAndSyncSettingsPage(
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            SharedSettingsPage.NETWORK_ACTIVITY -> NetworkDiagnosticsPage(
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            SharedSettingsPage.READER_SETTINGS,
            SharedSettingsPage.DICTIONARIES,
            SharedSettingsPage.ABOUT,
            -> Unit
        }
    }
}

@Composable
private fun SettingsHubContent(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onNavigate: (SharedSettingsPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val searchResults = remember(searchQuery) {
        if (searchQuery.isBlank()) emptyList() else SharedSettingsSearch.search(searchQuery)
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "search_box") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                placeholder = { Text("Search settings…") },
            )
        }

        if (searchQuery.isNotBlank()) {
            if (searchResults.isEmpty()) {
                item(key = "no_hits") {
                    Text(
                        text = "No matching settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            } else {
                items(searchResults, key = { it.name }) { entry ->
                    ListItem(
                        headlineContent = { Text(entry.title) },
                        supportingContent = { Text("${entry.page.title} · ${entry.summary}") },
                        modifier = Modifier.clickable {
                            onSearchQueryChange("")
                            onNavigate(entry.page)
                        },
                    )
                    HorizontalDivider()
                }
            }
        } else {
            val groups = listOf(
                Triple(SharedSettingsPage.READING, "Reading", "Reader settings, lookup panel, pitch accent, examples"),
                Triple(SharedSettingsPage.APPEARANCE, "Appearance", "Accent colour, animations, sounds, covers"),
                Triple(SharedSettingsPage.FLASHCARDS, "Flashcards & Anki", "FSRS limits, AnkiConnect (127.0.0.1:8765), deck"),
                Triple(SharedSettingsPage.DICTIONARIES, "Dictionaries", "Install, reorder, or download Yomitan dictionaries"),
                Triple(SharedSettingsPage.OCR_AND_MANGA, "OCR & Manga", "NDLOCR-Lite & Manga OCR models, watched folders, .tachibk sync"),
                Triple(SharedSettingsPage.AI_EXPLAIN, "AI Explanation", "Optional: explains sentences with your own Gemini key"),
                Triple(SharedSettingsPage.BOOKS_AND_SYNC, "Books & Sync", "Daily goal, sync folder, backup"),
                Triple(SharedSettingsPage.NETWORK_ACTIVITY, "Diagnostics & Network", "Session network log and diagnostics"),
                Triple(SharedSettingsPage.ABOUT, "About Honmani", "GPL-3.0-or-later, licences, credits, privacy policy"),
            )
            items(groups, key = { it.first.name }) { (page, title, subtitle) ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onNavigate(page) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    ListItem(
                        headlineContent = { Text(title) },
                        supportingContent = { Text(subtitle) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadingSettingsPage(
    onOpenReaderSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val prevSentence by container.appearanceSettings.showPreviousSentence.collectAsState()
    val lookupTextPct by container.appearanceSettings.lookupTextPercent.collectAsState()
    val lookupAnim by container.appearanceSettings.lookupAnimation.collectAsState()
    val showPitch by container.appearanceSettings.showPitch.collectAsState()
    val showBookCount by container.appearanceSettings.showBookCount.collectAsState()
    val showExamples by container.appearanceSettings.showExamples.collectAsState()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenReaderSettings),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                ListItem(
                    headlineContent = { Text("Reader settings") },
                    supportingContent = { Text("Font, size, colours, vertical/horizontal, continuous page-snap, furigana, E-ink") },
                )
            }
        }
        item {
            ToggleSettingRow(
                title = "Show previous sentence",
                subtitle = "Show the sentence before the tapped one in the lookup panel",
                checked = prevSentence,
                onCheckedChange = container.appearanceSettings::setShowPreviousSentence,
            )
            ToggleSettingRow(
                title = "Animate lookup panel",
                subtitle = "Turn off for instant opening on tap",
                checked = lookupAnim,
                onCheckedChange = container.appearanceSettings::setLookupAnimation,
            )
            ToggleSettingRow(
                title = "Show pitch accent",
                subtitle = "Draw pitch accent downsteps over readings",
                checked = showPitch,
                onCheckedChange = container.appearanceSettings::setShowPitch,
            )
            ToggleSettingRow(
                title = "Show uses in this book",
                subtitle = "Display how often the word appears in the open book",
                checked = showBookCount,
                onCheckedChange = container.appearanceSettings::setShowBookCount,
            )
            ToggleSettingRow(
                title = "Example sentences",
                subtitle = "Show Tatoeba example sentences in the lookup panel",
                checked = showExamples,
                onCheckedChange = container.appearanceSettings::setShowExamples,
            )
            Spacer(Modifier.height(8.dp))
            Text("Lookup text size · $lookupTextPct%", style = MaterialTheme.typography.titleSmall)
            Slider(
                value = lookupTextPct.toFloat(),
                onValueChange = { container.appearanceSettings.setLookupTextPercent(it.roundToInt()) },
                valueRange = AppearanceSettings.LOOKUP_TEXT_MIN.toFloat()..AppearanceSettings.LOOKUP_TEXT_MAX.toFloat(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSettingsPage(modifier: Modifier = Modifier) {
    val container = LocalHonmaniContainer.current
    val accent by container.appearanceSettings.accent.collectAsState()
    val sounds by container.appearanceSettings.sounds.collectAsState()
    val animations by container.appearanceSettings.animations.collectAsState()
    val showDifficulty by container.appearanceSettings.showDifficulty.collectAsState()
    val showWordFrequency by container.appearanceSettings.showWordFrequency.collectAsState()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Accent colour", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Accent.entries.forEach { option ->
                    FilterChip(
                        selected = accent == option,
                        onClick = { container.appearanceSettings.setAccent(option) },
                        label = { Text(option.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
        }
        item {
            ToggleSettingRow(
                title = "Animations",
                subtitle = "Smooth transitions and spinners (always disabled in E-ink mode)",
                checked = animations,
                onCheckedChange = container.appearanceSettings::setAnimations,
            )
            ToggleSettingRow(
                title = "Interface sounds",
                subtitle = "Soft feedback tones for reviews and milestones",
                checked = sounds,
                onCheckedChange = container.appearanceSettings::setSounds,
            )
            ToggleSettingRow(
                title = "Difficulty on covers",
                subtitle = "Display book difficulty badge on library covers",
                checked = showDifficulty,
                onCheckedChange = container.appearanceSettings::setShowDifficulty,
            )
            ToggleSettingRow(
                title = "Show frequency in Words",
                subtitle = "Show word frequency rank in the saved words list",
                checked = showWordFrequency,
                onCheckedChange = container.appearanceSettings::setShowWordFrequency,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlashcardsSettingsPage(
    onOpenDictionaries: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()

    val newPerDay by container.reviewSettings.newPerDay.collectAsState()
    val reviewsPerDay by container.reviewSettings.reviewsPerDay.collectAsState()
    val reviewInPanel by container.reviewSettings.reviewInPanel.collectAsState()
    val showSentence by container.reviewSettings.showSentence.collectAsState()
    val deck by container.ankiSettings.deck.collectAsState()

    var deckInput by remember(deck) { mutableStateOf(deck) }
    var ankiConnectStatus by remember { mutableStateOf<String?>(null) }
    var testingAnkiConnect by remember { mutableStateOf(false) }

    val connectedLabel = stringResource(Res.string.anki_connect_connected)
    val unreachableLabel = stringResource(Res.string.anki_connect_unreachable)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("FSRS Review", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("New words per day: $newPerDay", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReviewSettings.NEW_PER_DAY_CHOICES.forEach { count ->
                    FilterChip(
                        selected = newPerDay == count,
                        onClick = { container.reviewSettings.setNewPerDay(count) },
                        label = { Text(count.toString()) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (reviewsPerDay == ReviewLimit.NO_LIMIT) "Reviews per day: No limit" else "Reviews per day: $reviewsPerDay",
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReviewLimit.CHOICES.forEach { limit ->
                    FilterChip(
                        selected = reviewsPerDay == limit,
                        onClick = { container.reviewSettings.setReviewsPerDay(limit) },
                        label = { Text(if (limit == ReviewLimit.NO_LIMIT) "No limit" else limit.toString()) },
                    )
                }
            }
            ToggleSettingRow(
                title = "Show sentence on card front",
                subtitle = "Display saved context sentence with highlighted target word",
                checked = showSentence,
                onCheckedChange = container.reviewSettings::setShowSentence,
            )
            ToggleSettingRow(
                title = "Review due words while reading",
                subtitle = "Offer Forgot / Got it directly inside the lookup panel",
                checked = reviewInPanel,
                onCheckedChange = container.reviewSettings::setReviewInPanel,
            )
        }

        if (actions.supportsAnkiConnect || actions.isDesktop) {
            item(key = "anki_connect") {
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(Res.string.anki_connect_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(Res.string.anki_connect_details),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = {
                                if (testingAnkiConnect) return@OutlinedButton
                                testingAnkiConnect = true
                                ankiConnectStatus = null
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) {
                                        val api = container.ankiApi
                                        if (api is AnkiConnect) {
                                            api.isAvailable()
                                        } else {
                                            AnkiConnect().isAvailable()
                                        }
                                    }
                                    ankiConnectStatus = if (ok) connectedLabel else unreachableLabel
                                    testingAnkiConnect = false
                                }
                            },
                            enabled = !testingAnkiConnect,
                        ) {
                            Text(stringResource(Res.string.anki_connect_test))
                        }
                        ankiConnectStatus?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (msg == connectedLabel) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                    }
                }
            }
        }

        item(key = "anki_deck") {
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Text("Anki deck", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = deckInput,
                    onValueChange = { deckInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                Button(onClick = { container.ankiSettings.setDeck(deckInput) }) {
                    Text("Save")
                }
            }
        }

        item(key = "dicts_shortcut") {
            OutlinedButton(onClick = onOpenDictionaries) {
                Text("Manage dictionaries")
            }
        }
    }
}

@Composable
private fun OcrAndMangaSettingsPage(modifier: Modifier = Modifier) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()

    val mangaSnapshot by container.mangaLibraryStore.state.collectAsState()
    val autoApplyTachibk by container.tachibkSync.autoApply.collectAsState()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "ocr_models") {
            OcrModelsCard(
                ocrModelStore = container.ocrModelStore,
                mangaOcrModelStore = container.mangaOcrModelStore,
            )
        }

        item(key = "manga_folders") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.settings_manga_folders_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(Res.string.settings_manga_folders_details),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (mangaSnapshot.watchedFolders.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.settings_manga_folders_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        mangaSnapshot.watchedFolders.forEach { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(folder.displayName, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                container.mangaLibraryStore.removeWatchedFolder(folder.id)
                                            }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove folder")
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val picked = actions.pickFolder("Choose manga folder") ?: return@launch
                                withContext(Dispatchers.IO) {
                                    container.mangaLibraryStore.addWatchedFolder(picked.handle, picked.displayName)
                                }
                            }
                        },
                    ) {
                        Text(stringResource(Res.string.settings_manga_folders_add))
                    }
                }
            }
        }

        item(key = "mihon_auto_sync") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    ToggleSettingRow(
                        title = stringResource(Res.string.settings_mihon_auto_sync_title),
                        subtitle = stringResource(Res.string.settings_mihon_auto_sync_details),
                        checked = autoApplyTachibk,
                        onCheckedChange = container.tachibkSync::setAutoApply,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiExplainSettingsPage(modifier: Modifier = Modifier) {
    val container = LocalHonmaniContainer.current
    val hasGoogleKey by container.ankiSettings.hasGoogleKey.collectAsState()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "ai_section") {
            AiSettingsSection(
                aiSettings = container.aiSettings,
                geminiClient = container.geminiClient,
                hasGoogleCloudKey = hasGoogleKey,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BooksAndSyncSettingsPage(modifier: Modifier = Modifier) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()

    val goalEnabled by container.readingGoalSettings.enabled.collectAsState()
    val goalMinutes by container.readingGoalSettings.minutes.collectAsState()
    val syncState by container.syncFolder.state.collectAsState()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "goal") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ToggleSettingRow(
                        title = "Daily reading goal",
                        subtitle = "Track daily reading minutes and streaks",
                        checked = goalEnabled,
                        onCheckedChange = container.readingGoalSettings::setEnabled,
                    )
                    if (goalEnabled) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReadingGoal.PRESETS.forEach { mins ->
                                FilterChip(
                                    selected = goalMinutes == mins,
                                    onClick = { container.readingGoalSettings.setMinutes(mins) },
                                    label = { Text("${mins} min") },
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "sync_folder") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Sync folder", style = MaterialTheme.typography.titleMedium)
                    val summary = when (val s = syncState) {
                        SyncFolderState.Off -> "Off — pick a synced folder (Syncthing, Nextcloud, Drive) to sync across devices."
                        is SyncFolderState.On -> "Active: ${s.name ?: "Selected folder"}"
                        is SyncFolderState.Unavailable -> "Unavailable: ${s.name ?: "Folder missing"}"
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val picked = actions.pickFolder("Choose sync folder") ?: return@launch
                                    withContext(Dispatchers.IO) {
                                        if (container.syncFolder.choose(picked.handle)) {
                                            container.syncWithFolder()
                                        }
                                    }
                                }
                            },
                        ) {
                            Text("Choose folder")
                        }
                        if (syncState !is SyncFolderState.Off) {
                            Button(onClick = { container.syncWithFolder() }) {
                                Text("Sync now")
                            }
                        }
                    }
                }
            }
        }

        item(key = "auto_backup") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Backup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Write a fresh local snapshot of books, words, FSRS cards, and manga progress.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { container.saveAutoBackup(force = true) }) {
                        Text("Save backup now")
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkDiagnosticsPage(modifier: Modifier = Modifier) {
    val container = LocalHonmaniContainer.current
    val entries by container.networkLog.flow.collectAsState()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "net_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Session network activity (${entries.size})", style = MaterialTheme.typography.titleMedium)
                if (entries.isNotEmpty()) {
                    TextButton(onClick = container.networkLog::clear) { Text("Clear") }
                }
            }
            Text(
                text = "Only hosts and HTTP outcomes are recorded in memory for this session.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (entries.isEmpty()) {
            item(key = "net_empty") {
                Text(
                    text = "No network requests made in this session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            items(entries) { entry ->
                ListItem(
                    headlineContent = { Text("${entry.host} · ${entry.result}") },
                    supportingContent = { Text(entry.purpose.name.lowercase().replace('_', ' ')) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
