package app.honmani.reader.ui.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.words.KanjiGroup
import app.honmani.reader.data.words.KanjiMap
import app.honmani.reader.data.words.KanjiState
import app.honmani.reader.data.words.MappedKanji
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.lookup.Furigana
import app.honmani.reader.lookup.KanjiInfo
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.kanji_first_met
import app.honmani.reader.sharedui.resources.kanji_grade
import app.honmani.reader.sharedui.resources.kanji_map_count
import app.honmani.reader.sharedui.resources.kanji_map_group_count
import app.honmani.reader.sharedui.resources.kanji_map_group_known
import app.honmani.reader.sharedui.resources.kanji_map_known
import app.honmani.reader.sharedui.resources.kanji_map_learning
import app.honmani.reader.sharedui.resources.kanji_map_met
import app.honmani.reader.sharedui.resources.kanji_map_no_words
import app.honmani.reader.sharedui.resources.kanji_map_others
import app.honmani.reader.sharedui.resources.kanji_map_secondary
import app.honmani.reader.sharedui.resources.kanji_map_title
import app.honmani.reader.sharedui.resources.kanji_map_unseen
import app.honmani.reader.sharedui.resources.kanji_map_words
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.library.TellKnownWords
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.reader.Headword
import app.honmani.reader.ui.reader.KanjiCard
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.words.ReadWordDetails
import app.honmani.reader.ui.words.selectedChipColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The way into the kanji map from Progress, with how many of the everyday kanji were met so far. */
@Composable
fun KanjiMapEntry() {
    val container = LocalHonmaniContainer.current
    val map by container.kanjiMap.collectAsStateWithLifecycle(null)
    var open by rememberSaveable { mutableStateOf(false) }
    // Without a kanji dictionary there is no list to show.
    val current = map?.takeIf { it.total > 0 } ?: return
    if (open) KanjiMapDialog(current, onDismiss = { open = false })
    Card(
        onClick = { open = true },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.kanji_map_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            KanjiSky(current)
            Text(
                stringResource(Res.string.kanji_map_count, number(current.met.toLong()), number(current.total.toLong()), number(current.known.toLong())),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.clearAndSetSemantics {}) {
                for (state in listOf(KanjiState.MET, KanjiState.LEARNING, KanjiState.KNOWN)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(9.dp).background(skyColor(state), CircleShape))
                        Text(stringResource(nameOf(state)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (current.known < TOLD_LITTLE) TellKnownWords()
        }
    }
}

/** Fewer known kanji than this: the reader has most likely told Honmani nothing yet. */
private const val TOLD_LITTLE = 20

private class Look(val fill: Color, val text: Color, val border: BorderStroke?)

@Composable
private fun lookOf(state: KanjiState): Look {
    val colors = MaterialTheme.colorScheme
    if (LocalEInk.current) {
        return when (state) {
            KanjiState.KNOWN -> Look(colors.primary, colors.onPrimary, null)
            KanjiState.LEARNING -> Look(colors.surfaceContainerHighest, colors.onSurface, BorderStroke(1.dp, colors.outline))
            KanjiState.MET -> Look(colors.surface, colors.onSurface, BorderStroke(1.dp, colors.outline))
            KanjiState.UNSEEN -> Look(colors.surface, colors.outline, null)
        }
    }
    return when (state) {
        KanjiState.KNOWN -> Look(colors.primary, colors.onPrimary, null)
        KanjiState.LEARNING -> Look(colors.primary.copy(alpha = 0.45f), colors.onSurface, null)
        // An edge as well: on black the faint fill alone looked like a kanji never met.
        KanjiState.MET -> Look(colors.primary.copy(alpha = 0.16f), colors.onSurface, BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)))
        KanjiState.UNSEEN -> Look(colors.surfaceContainerLow, colors.outline, null)
    }
}

private fun nameOf(state: KanjiState): StringResource = when (state) {
    KanjiState.KNOWN -> Res.string.kanji_map_known
    KanjiState.LEARNING -> Res.string.kanji_map_learning
    KanjiState.MET -> Res.string.kanji_map_met
    KanjiState.UNSEEN -> Res.string.kanji_map_unseen
}

@Composable
private fun nameOf(group: KanjiGroup): String = when (val grade = group.grade) {
    null -> stringResource(Res.string.kanji_map_others)
    KanjiMap.SECONDARY -> stringResource(Res.string.kanji_map_secondary)
    else -> stringResource(Res.string.kanji_grade, grade)
}

/** Every everyday kanji by school grade, brighter the better the reader knows it; a tap opens it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun KanjiMapDialog(map: KanjiMap, onDismiss: () -> Unit) {
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                HonmaniTopAppBar(
                    title = stringResource(Res.string.kanji_map_title),
                    onBack = onDismiss,
                    backDescription = stringResource(Res.string.action_back),
                )
            },
        ) { padding ->
          val grid = rememberLazyGridState()
          // Where each group's title is in the grid, after the head.
          val starts = remember(map) { map.groups.runningFold(1) { at, group -> at + 1 + group.kanji.size }.dropLast(1) }
          val current by remember(starts) { derivedStateOf { starts.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceAtLeast(0) } }
          Column(modifier = Modifier.padding(padding)) {
            GroupChips(map.groups, current, onGroup = { grid.requestScrollToItem(starts[it]) })
            LazyVerticalGrid(
                state = grid,
                // Larger squares for larger letters.
                columns = GridCells.Adaptive(44.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "head") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        Text(
                            stringResource(Res.string.kanji_map_count, number(map.met.toLong()), number(map.total.toLong()), number(map.known.toLong())),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (state in KanjiState.entries.reversed()) Legend(state)
                        }
                    }
                }
                for (group in map.groups) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "group ${group.grade}", contentType = "group") {
                        FlowRow(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp).semantics(mergeDescendants = true) { heading() },
                        ) {
                            Text(nameOf(group), style = MaterialTheme.typography.titleSmall)
                            if (group.grade != null) {
                                Text(
                                    if (group.known > 0) {
                                        stringResource(Res.string.kanji_map_group_known, group.met, group.kanji.size, group.known)
                                    } else {
                                        stringResource(Res.string.kanji_map_group_count, group.met, group.kanji.size)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    items(group.kanji, key = { it.character }, contentType = { "kanji" }) { kanji -> Cell(kanji, onClick = { shown = kanji.character }) }
                }
            }
          }
        }
        val kanji = shown?.let { character -> remember(map, character) { map.groups.firstNotNullOfOrNull { group -> group.kanji.find { it.character == character } } } }
        if (kanji != null) KanjiSheet(kanji, onDismiss = { shown = null })
    }
}

/** The school years to jump to; the one on screen is marked. */
@Composable
private fun GroupChips(groups: List<KanjiGroup>, current: Int, onGroup: (Int) -> Unit) {
    val row = rememberLazyListState()
    val motion = LocalMotionEnabled.current
    LaunchedEffect(current) {
        val to = (current - 1).coerceAtLeast(0)
        if (motion) row.animateScrollToItem(to) else row.scrollToItem(to)
    }
    LazyRow(state = row, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        itemsIndexed(groups) { index, group ->
            FilterChip(selected = index == current, onClick = { onGroup(index) }, label = { Text(nameOf(group)) }, colors = selectedChipColors())
        }
    }
}

@Composable
private fun Legend(state: KanjiState) {
    val look = lookOf(state)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // Beside a word the faintest one needs an edge to be seen; in the map the neighbours give it one.
        Surface(color = look.fill, border = look.border ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape = RoundedCornerShape(4.dp), modifier = Modifier.size(14.dp)) {}
        Text(stringResource(nameOf(state)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Cell(kanji: MappedKanji, onClick: () -> Unit) {
    val look = lookOf(kanji.state)
    val state = stringResource(nameOf(kanji.state))
    Surface(
        onClick = onClick,
        color = look.fill,
        contentColor = look.text,
        border = look.border,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.aspectRatio(1f).semantics {
            contentDescription = kanji.character
            stateDescription = state
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                kanji.character,
                style = MaterialTheme.typography.titleLarge.ja(),
                fontWeight = if (kanji.state == KanjiState.KNOWN) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** How far the reader is with the kanji, and where it began: the first word with it that was looked up. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KanjiStory(kanji: MappedKanji, modifier: Modifier = Modifier) {
    val words = LocalHonmaniContainer.current.wordRepository
    val first by produceState<WordEntity?>(null, kanji.character) { value = words.firstLookedUpWith(kanji.character) }
    val look = lookOf(kanji.state)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Surface(color = look.fill, contentColor = look.text, border = look.border, shape = RoundedCornerShape(8.dp)) {
            Text(stringResource(nameOf(kanji.state)), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
        first?.let {
            val day = LocalHonmaniContainer.current.dayClock.date(it.firstLookedUpAt)
            Text(
                stringResource(Res.string.kanji_first_met, day.format(mediumDateFormat()), it.expression),
                style = MaterialTheme.typography.bodySmall.ja(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** In the lookup panel: the reader's own words with the kanji, to tap; nothing for one not met yet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OwnKanjiWords(character: String, onLookupWord: (String) -> Unit, modifier: Modifier = Modifier) {
    val container = LocalHonmaniContainer.current
    val own by produceState<MappedKanji?>(null, character) {
        value = container.kanjiMap.first().groups.firstNotNullOfOrNull { group -> group.kanji.find { it.character == character } }
    }
    val kanji = own?.takeIf { it.state != KanjiState.UNSEEN } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        KanjiStory(kanji)
        if (kanji.words.isNotEmpty()) {
            Text(stringResource(Res.string.kanji_map_words), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (word in kanji.words) {
                    SuggestionChip(onClick = { onLookupWord(word) }, label = { Text(word, style = MaterialTheme.typography.titleMedium.ja()) })
                }
            }
        }
    }
}

/** What the kanji means and how it is read, and the reader's own words with it, each with its reading and meaning. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KanjiSheet(kanji: MappedKanji, onDismiss: () -> Unit) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val info by produceState<KanjiInfo?>(null, kanji.character) { value = container.dictionaryLookup.kanji(kanji.character)[kanji.character] }
    // The words come at once, their readings and meanings as they are looked up.
    val entries by produceState(emptyMap<String, LookupGroup>(), kanji.words) {
        withContext(Dispatchers.Default) {
            for (word in kanji.words) {
                val entry = ReadWordDetails.entryFor(word, LookupGroups.from(container.dictionaryLookup.lookup(word))) ?: continue
                value = value + (word to entry)
            }
        }
    }
    PullDownSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            info?.let { KanjiCard(it, Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp)) }
            KanjiStory(kanji, Modifier.padding(horizontal = 24.dp).padding(bottom = 16.dp))
            Text(
                stringResource(if (kanji.words.isEmpty()) Res.string.kanji_map_no_words else Res.string.kanji_map_words),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            for (word in kanji.words) {
                val entry = entries[word]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { actions.openInDictionary(word) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                ) {
                    Headword(remember(word, entry) { Furigana.segments(word, entry?.reading.orEmpty()) })
                    Text(
                        entry?.sections?.firstOrNull()?.senses?.firstOrNull()?.glosses?.joinToString("; ").orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
