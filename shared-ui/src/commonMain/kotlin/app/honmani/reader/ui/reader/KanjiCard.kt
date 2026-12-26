package app.honmani.reader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.lookup.KanjiInfo
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.kanji_frequency
import app.honmani.reader.sharedui.resources.kanji_grade
import app.honmani.reader.sharedui.resources.kanji_jouyou
import app.honmani.reader.sharedui.resources.kanji_kunyomi
import app.honmani.reader.sharedui.resources.kanji_names
import app.honmani.reader.sharedui.resources.kanji_onyomi
import app.honmani.reader.sharedui.resources.kanji_readings_more
import app.honmani.reader.sharedui.resources.kanji_strokes
import app.honmani.reader.sharedui.resources.lookup_kanji_title
import app.honmani.reader.sharedui.resources.lookup_show_kanji
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The kanji of the word with their meanings, in the full view; each opens its entry. */
@Composable
internal fun KanjiOfWord(expression: String, kanji: Map<String, KanjiInfo>, onShowKanji: (String) -> Unit) {
    val shown = remember(expression, kanji) { JapaneseText.kanjiIn(expression).mapNotNull { kanji[it] } }
    if (shown.isEmpty()) return
    val showKanji = stringResource(Res.string.lookup_show_kanji)
    Column {
        Text(
            text = stringResource(Res.string.lookup_kanji_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        shown.forEach { info ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = showKanji, role = Role.Button) { onShowKanji(info.character) }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(info.character, style = MaterialTheme.typography.titleLarge.ja())
                Text(
                    text = info.meanings.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One kanji: meanings, readings, stroke count, school grade and how common it is. */
@Composable
internal fun KanjiCard(kanji: KanjiInfo, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                kanji.character,
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, lineHeight = 72.sp).ja(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(kanji.meanings.joinToString(", "), style = MaterialTheme.typography.titleMedium)
                val facts = listOfNotNull(
                    kanji.strokes?.let { pluralStringResource(Res.plurals.kanji_strokes, it, it) },
                    when (kanji.level) {
                        KanjiInfo.Level.SCHOOL -> stringResource(Res.string.kanji_grade, kanji.grade ?: 0)
                        KanjiInfo.Level.JOUYOU -> stringResource(Res.string.kanji_jouyou)
                        KanjiInfo.Level.NAMES -> stringResource(Res.string.kanji_names)
                        null -> null
                    },
                    kanji.frequency?.let { stringResource(Res.string.kanji_frequency, it) },
                )
                if (facts.isNotEmpty()) {
                    Text(
                        text = facts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        KanjiReadings(stringResource(Res.string.kanji_onyomi), KanjiInfo.tidy(kanji.onyomi).map { AnnotatedString(it) })
        val okurigana = SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)
        KanjiReadings(
            stringResource(Res.string.kanji_kunyomi),
            KanjiInfo.tidy(kanji.kunyomi).map { reading ->
                // "た.べる": the kanji reads た, べる is written after it in kana.
                buildAnnotatedString {
                    val dot = reading.indexOf('.')
                    if (dot < 0) {
                        append(reading)
                    } else {
                        append(reading.substring(0, dot))
                        withStyle(okurigana) { append(reading.substring(dot + 1)) }
                    }
                }
            },
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Text(
                text = LookupGroups.shortTitle(kanji.dictionaryTitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun KanjiReadings(label: String, readings: List<AnnotatedString>) {
    if (readings.isEmpty()) return
    // 上 and 生 have a dozen: the usual ones first, the rest on a tap.
    var all by remember(readings) { mutableStateOf(readings.size <= SHOWN_READINGS + 1) }
    val more = stringResource(Res.string.kanji_readings_more, readings.size - SHOWN_READINGS)
    val moreStyle = SpanStyle(color = MaterialTheme.colorScheme.primary, fontSize = MaterialTheme.typography.labelLarge.fontSize)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .widthIn(min = 32.dp)
                .alignByBaseline(),
        )
        Text(
            text = buildAnnotatedString {
                (if (all) readings else readings.take(SHOWN_READINGS)).forEachIndexed { i, reading ->
                    if (i > 0) append("、")
                    append(reading)
                }
                if (!all) withStyle(moreStyle) { append("  ${more.replace(' ', NO_BREAK)}") }
            },
            style = MaterialTheme.typography.bodyLarge.ja(),
            modifier = Modifier.alignByBaseline().then(if (all) Modifier else Modifier.clickable(role = Role.Button) { all = true }),
        )
    }
}

private const val SHOWN_READINGS = 5
private const val NO_BREAK = '\u00A0'
