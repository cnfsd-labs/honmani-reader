package app.honmani.reader.sharedui.words

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.WordCounts
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.nav_words
import app.honmani.reader.sharedui.resources.word_deleted
import app.honmani.reader.sharedui.theme.ja
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private enum class WordsTab(val label: String) {
    LEARNING("Learning"),
    KNOWN("Known"),
    IGNORED("Ignored"),
}

/**
 * Shared saved-words screen with Learning / Known / Ignored tabs, live search, audio playback,
 * status actions, and a launch button for FSRS review sessions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedWordsScreen(
    onStartReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by rememberSaveable { mutableStateOf(WordsTab.LEARNING) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    val counts by container.wordRepository.counts.collectAsState(initial = WordCounts())
    val learning by container.wordRepository.learning.collectAsState(initial = emptyList())
    val learned by container.wordRepository.learned.collectAsState(initial = emptyList())
    val ignored by container.wordRepository.ignored.collectAsState(initial = emptyList())

    val dueWords by remember(container) {
        container.reviewRepository.observeDueToday(container.reviewSettings.reviewsPerDay)
    }.collectAsState(initial = emptyList())
    val newAvailable by remember(container) {
        container.reviewRepository.observeNewAvailable(container.reviewSettings.newPerDay)
    }.collectAsState(initial = 0)

    val activeList = when (selectedTab) {
        WordsTab.LEARNING -> learning
        WordsTab.KNOWN -> learned
        WordsTab.IGNORED -> ignored
    }

    val filtered = remember(activeList, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            activeList
        } else {
            activeList.filter { w ->
                w.expression.lowercase().contains(needle) ||
                    w.reading.lowercase().contains(needle) ||
                    w.gloss.lowercase().contains(needle)
            }
        }
    }

    val totalReviewable = dueWords.size + newAvailable

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.nav_words)) },
                actions = {
                    IconButton(onClick = {
                        searchVisible = !searchVisible
                        // A hidden search would still hide words.
                        if (!searchVisible) query = ""
                    }) {
                        Icon(
                            imageVector = if (searchVisible) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search words",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Review launcher card
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Review",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "${dueWords.size} due · $newAvailable new available",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Button(
                        onClick = onStartReview,
                        enabled = totalReviewable > 0,
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Text("Review")
                    }
                }
            }

            if (searchVisible) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    singleLine = true,
                    placeholder = { Text("Search word, reading, or meaning…") },
                )
            }

            PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
                WordsTab.entries.forEach { tab ->
                    val count = when (tab) {
                        WordsTab.LEARNING -> counts.learning
                        WordsTab.KNOWN -> counts.learned
                        WordsTab.IGNORED -> ignored.size
                    }
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = { Text("${tab.label} ($count)") },
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when {
                            query.isNotBlank() -> "No matching words."
                            selectedTab == WordsTab.LEARNING -> "No words yet. Words you look up are saved here."
                            else -> "No words in ${selectedTab.label} yet."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(filtered, key = { it.id }) { word ->
                        WordListRow(
                            word = word,
                            onSpeak = { container.speakWord(word.expression, word.reading) },
                            onPromoteOrRestore = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        when {
                                            word.ignored -> container.wordRepository.setIgnored(word.id, false)
                                            word.status == WordStatus.LEARNING -> container.wordRepository.markLearned(word.id)
                                            else -> container.wordRepository.markLearning(word.id)
                                        }
                                    }
                                }
                            },
                            onDelete = {
                                scope.launch {
                                    val deleted = withContext(Dispatchers.IO) { container.wordRepository.delete(word.id) }
                                        ?: return@launch
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val answer = snackbarHostState.showSnackbar(
                                        message = getString(Res.string.word_deleted, word.expression),
                                        actionLabel = getString(Res.string.action_undo),
                                        duration = SnackbarDuration.Long,
                                    )
                                    if (answer == SnackbarResult.ActionPerformed) {
                                        withContext(Dispatchers.IO) { container.wordRepository.restore(deleted) }
                                    }
                                }
                            },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun WordListRow(
    word: WordEntity,
    onSpeak: () -> Unit,
    onPromoteOrRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = word.expression,
                    style = MaterialTheme.typography.titleMedium.ja(),
                )
                if (word.reading.isNotBlank() && word.reading != word.expression) {
                    Text(
                        text = word.reading,
                        style = MaterialTheme.typography.bodySmall.ja(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (word.starred) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Starred",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (word.gloss.isNotBlank()) {
                Text(
                    text = word.gloss,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${word.lookupCount}× looked up",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onSpeak) {
            Icon(painter = painterResource(Res.drawable.ic_listen), contentDescription = "Listen")
        }
        IconButton(onClick = onPromoteOrRestore) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = when {
                    word.ignored -> "Restore word"
                    word.status == WordStatus.LEARNING -> "Mark known"
                    else -> "Move to learning"
                },
                tint = if (word.status == WordStatus.LEARNED && !word.ignored) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, contentDescription = "Delete word")
        }
    }
}
