package app.honmani.reader.ui.progress

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.words.KanjiGroup
import app.honmani.reader.data.words.KanjiMap
import app.honmani.reader.data.words.KanjiState
import app.honmani.reader.data.words.MappedKanji
import app.honmani.reader.lookup.KanjiInfo
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.kanji_grade
import app.honmani.reader.sharedui.resources.kanji_map_count
import app.honmani.reader.sharedui.resources.kanji_map_group_count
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
import app.honmani.reader.ui.reader.KanjiCard
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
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
            StateBar(current)
            Text(
                stringResource(Res.string.kanji_map_count, number(current.met.toLong()), number(current.total.toLong()), number(current.known.toLong())),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Known, learning and met as one bar of all everyday kanji. */
@Composable
private fun StateBar(map: KanjiMap) {
    val counts = remember(map) { map.groups.filter { it.grade != null }.flatMap { it.kanji }.groupingBy { it.state }.eachCount() }
    // The track shows through where nothing was met yet: a card and an unseen kanji share a colour.
    Surface(shape = RoundedCornerShape(5.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.clearAndSetSemantics {}) {
            for (state in KanjiState.entries.reversed()) {
                val count = counts[state] ?: continue
                val look = lookOf(state)
                Surface(color = if (state == KanjiState.UNSEEN) Color.Transparent else look.fill, border = look.border, modifier = Modifier.weight(count.toFloat())) {
                    Box(Modifier.fillMaxWidth().padding(5.dp))
                }
            }
        }
    }
}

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
        KanjiState.MET -> Look(colors.primary.copy(alpha = 0.18f), colors.onSurface, null)
        KanjiState.UNSEEN -> Look(colors.surfaceContainer, colors.outline, null)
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
            LazyVerticalGrid(
                columns = GridCells.Adaptive(44.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.padding(padding).fillMaxSize(),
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
                        Row(modifier = Modifier.padding(top = 16.dp, bottom = 6.dp).semantics(mergeDescendants = true) { heading() }) {
                            Text(nameOf(group), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (group.grade != null) {
                                Text(
                                    stringResource(Res.string.kanji_map_group_count, group.met, group.kanji.size),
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
        val kanji = shown?.let { character -> remember(map, character) { map.groups.firstNotNullOfOrNull { group -> group.kanji.find { it.character == character } } } }
        if (kanji != null) KanjiSheet(kanji, onDismiss = { shown = null })
    }
}

@Composable
private fun Legend(state: KanjiState) {
    val look = lookOf(state)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(color = look.fill, border = look.border, shape = RoundedCornerShape(4.dp), modifier = Modifier.size(14.dp)) {}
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

/** What the kanji means and how it is read, and the reader's own words with it. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun KanjiSheet(kanji: MappedKanji, onDismiss: () -> Unit) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val info by produceState<KanjiInfo?>(null, kanji.character) { value = container.dictionaryLookup.kanji(kanji.character)[kanji.character] }
    PullDownSheet(onDismiss = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            info?.let { KanjiCard(it) }
            if (kanji.words.isEmpty()) {
                Text(stringResource(Res.string.kanji_map_no_words), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(stringResource(Res.string.kanji_map_words), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (word in kanji.words) {
                        SuggestionChip(onClick = { actions.openInDictionary(word) }, label = { Text(word, style = MaterialTheme.typography.bodyLarge.ja()) })
                    }
                }
            }
        }
    }
}
