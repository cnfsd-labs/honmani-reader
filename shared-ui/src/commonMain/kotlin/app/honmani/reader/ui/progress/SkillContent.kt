package app.honmani.reader.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.stats.Skill
import app.honmani.reader.data.stats.SkillEstimate
import app.honmani.reader.data.stats.SkillPoint
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.book_difficulty
import app.honmani.reader.sharedui.resources.progress_skill
import app.honmani.reader.sharedui.resources.skill_based_on
import app.honmani.reader.sharedui.resources.skill_fitting
import app.honmani.reader.sharedui.resources.skill_from_speed
import app.honmani.reader.sharedui.resources.skill_how
import app.honmani.reader.sharedui.resources.skill_measuring
import app.honmani.reader.sharedui.resources.skill_parts
import app.honmani.reader.sharedui.resources.skill_short
import app.honmani.reader.sharedui.resources.skill_trend
import app.honmani.reader.sharedui.resources.skill_trend_description
import app.honmani.reader.sharedui.resources.skill_value
import app.honmani.reader.sharedui.resources.skill_vocabulary_waiting
import app.honmani.reader.ui.InfoButton
import app.honmani.reader.ui.InfoDialog
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.difficultyBand
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The reader's skill on the books' difficulty scale, its course over the last weeks, and books that fit it. */
@Composable
fun SkillSection(state: ProgressUiState, onOpenBook: (Long) -> Unit) {
    SkillCard(state.skill)
    // One or two points are no course yet.
    if (state.skill.trend.count { it.skill != null } >= MIN_TREND_WEEKS) SkillTrend(state.skill.trend)
    if (state.fitting.isNotEmpty()) FittingBooks(state.fitting, onOpenBook)
}

@Composable
private fun SkillCard(skill: SkillEstimate) {
    var explaining by rememberSaveable { mutableStateOf(false) }
    val value = skill.current
    if (explaining) {
        val vocabulary = skill.vocabulary
        val fluency = skill.fluency
        val details = listOfNotNull(
            if (vocabulary != null && fluency != null) {
                stringResource(Res.string.skill_parts, vocabulary.score, number(vocabulary.estimate.words.toLong()), fluency)
            } else {
                null
            },
            if (value != null) stringResource(Res.string.skill_based_on, duration(skill.gradedSeconds)) else null,
            if (value != null && vocabulary == null && skill.gradedCharacters < Skill.VOCABULARY_MIN_CHARACTERS) {
                stringResource(
                    Res.string.skill_vocabulary_waiting,
                    number(Skill.VOCABULARY_MIN_CHARACTERS),
                    number(skill.gradedCharacters),
                )
            } else {
                null
            },
        ).joinToString(" ")
        InfoDialog(
            stringResource(Res.string.progress_skill),
            listOf(details, stringResource(Res.string.skill_how)).filter { it.isNotEmpty() }.joinToString("\n\n"),
            onDismiss = { explaining = false },
        )
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (value != null) stringResource(Res.string.skill_value, value) else stringResource(Res.string.progress_skill),
                    style = if (value != null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                    color = if (value != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                InfoButton(stringResource(Res.string.progress_skill), onClick = { explaining = true })
            }
            if (value != null) {
                Text(difficultyBand(value), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 12.dp))
                SkillRoad(value, Modifier.fillMaxWidth().padding(end = 12.dp, top = 14.dp))
                val vocabulary = skill.vocabulary
                val fluency = skill.fluency
                val note = when {
                    vocabulary != null && fluency != null -> stringResource(Res.string.skill_short, vocabulary.score, fluency)
                    skill.gradedCharacters < Skill.VOCABULARY_MIN_CHARACTERS -> stringResource(Res.string.skill_from_speed)
                    else -> null
                }
                note?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            } else {
                Text(
                    stringResource(
                        Res.string.skill_measuring,
                        skill.gradedSeconds / 60,
                        Skill.MIN_SECONDS / 60,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp),
                )
                ProgressBar(
                    progress = { (skill.gradedSeconds.toFloat() / Skill.MIN_SECONDS).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                )
            }
        }
    }
}

/** The skill at the end of each of the last weeks, as a line; weeks before the first measurement are left out. */
@Composable
private fun SkillTrend(trend: List<SkillPoint>) {
    val values = trend.mapNotNull { it.skill }
    val low = (values.min() - 5).coerceAtLeast(0)
    val high = (values.max() + 5).coerceAtMost(100)
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                pluralStringResource(Res.plurals.skill_trend, trend.size, trend.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // The chart is one stop that says where the line starts and ends and its range.
            val description = if (values.size == 1) {
                "${values[0]}"
            } else {
                stringResource(Res.string.skill_trend_description, values.first(), values.last(), values.min(), values.max())
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(120.dp),
                ) {
                    fun point(index: Int, value: Int) = Offset(
                        x = if (trend.size > 1) size.width * index / (trend.size - 1) else size.width / 2,
                        y = size.height * (1f - (value - low).toFloat() / (high - low).coerceAtLeast(1)),
                    )
                    drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                    var previous: Offset? = null
                    trend.forEachIndexed { index, week ->
                        val value = week.skill ?: return@forEachIndexed
                        val here = point(index, value)
                        previous?.let { drawLine(color, it, here, strokeWidth = 2.dp.toPx()) }
                        drawCircle(color, radius = 3.dp.toPx(), center = here)
                        previous = here
                    }
                }
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .height(120.dp)
                        .padding(start = 8.dp),
                ) {
                    Text("$high", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$low", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private const val MIN_TREND_WEEKS = 3

@Composable
private fun FittingBooks(books: List<FittingBook>, onOpen: (Long) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Text(
                stringResource(Res.string.skill_fitting),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            // Each row opens its book.
            for (book in books) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onOpen(book.id) }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text(
                        book.title,
                        style = MaterialTheme.typography.bodyLarge.ja(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(Res.string.book_difficulty, book.difficulty),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}
