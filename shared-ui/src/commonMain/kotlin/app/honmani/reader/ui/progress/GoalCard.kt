package app.honmani.reader.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.stats.GoalProgress
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.progress_goal_best
import app.honmani.reader.sharedui.resources.progress_goal_choices_hidden
import app.honmani.reader.sharedui.resources.progress_goal_choices_shown
import app.honmani.reader.sharedui.resources.progress_goal_hide_choices
import app.honmani.reader.sharedui.resources.progress_goal_off
import app.honmani.reader.sharedui.resources.progress_goal_set
import app.honmani.reader.sharedui.resources.progress_goal_show_choices
import app.honmani.reader.sharedui.resources.stats_goal_met
import app.honmani.reader.sharedui.resources.stats_goal_progress
import app.honmani.reader.sharedui.resources.stats_goal_streak
import app.honmani.reader.sharedui.resources.stats_goal_title
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.settings.GoalMinutesChips
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The daily reading goal on Overview. Off: one compact card that opens the choices (same chips as
 * Settings) and turns the goal on with the pick. On: today against the goal and the streaks; a tap
 * opens the chips again, with a button to turn it off. Both write the same [ReadingGoalSettings] as Settings.
 */
@Composable
fun GoalCard(goal: GoalProgress?) {
    val actions = LocalPlatformActions.current
    val settings = LocalHonmaniContainer.current.readingGoalSettings
    var open by rememberSaveable { mutableStateOf(false) }
    val clickLabel = stringResource(if (open) Res.string.progress_goal_hide_choices else Res.string.progress_goal_show_choices)
    val state = stringResource(if (open) Res.string.progress_goal_choices_shown else Res.string.progress_goal_choices_hidden)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardDefaults.shape)
            .clickable(onClickLabel = clickLabel) { open = !open }
            .semantics { stateDescription = state },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (goal == null) {
                        Text(stringResource(Res.string.progress_goal_set), style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text(
                            stringResource(Res.string.stats_goal_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val minutes = (goal.secondsToday / 60).toInt()
                        Text(
                            if (goal.met) {
                                stringResource(Res.string.stats_goal_met, minutes)
                            } else {
                                stringResource(Res.string.stats_goal_progress, minutes, goal.goalMinutes)
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (goal != null) {
                ProgressBar(progress = { goal.fraction }, modifier = Modifier.fillMaxWidth())
                val streaks = buildList {
                    if (goal.streak > 0) add(pluralStringResource(Res.plurals.stats_goal_streak, goal.streak, goal.streak))
                    if (goal.bestStreak > 0) add(pluralStringResource(Res.plurals.progress_goal_best, goal.bestStreak, goal.bestStreak))
                }
                if (streaks.isNotEmpty()) {
                    Text(
                        streaks.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (open) {
                GoalMinutesChips(
                    selected = goal?.goalMinutes,
                    onChosen = { minutes ->
                        settings.setMinutes(minutes)
                        settings.setEnabled(true)
                        actions.refreshWidget()
                        open = false
                    },
                )
                if (goal != null) {
                    TextButton(
                        onClick = {
                            settings.setEnabled(false)
                            actions.refreshWidget()
                            open = false
                        },
                    ) { Text(stringResource(Res.string.progress_goal_off)) }
                }
            }
        }
    }
}
