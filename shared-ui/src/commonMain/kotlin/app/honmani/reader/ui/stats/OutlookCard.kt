package app.honmani.reader.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.review.ReviewOutlook
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.stats_outlook
import app.honmani.reader.sharedui.resources.stats_outlook_firm
import app.honmani.reader.sharedui.resources.stats_outlook_longer
import app.honmani.reader.sharedui.resources.stats_outlook_note
import app.honmani.reader.sharedui.resources.stats_outlook_week
import app.honmani.reader.sharedui.resources.stats_outlook_weeks
import app.honmani.reader.ui.progress.Forecast
import org.jetbrains.compose.resources.stringResource

/** What the reviews hold: the cards of the next two weeks, and how firmly the words in review sit. */
@Composable
internal fun OutlookCard(outlook: ReviewOutlook) {
    val primary = MaterialTheme.colorScheme.primary
    val parts = listOf(
        Triple(outlook.fresh, stringResource(Res.string.stats_outlook_week), primary.copy(alpha = 0.5f)),
        Triple(outlook.settling, stringResource(Res.string.stats_outlook_weeks), primary.copy(alpha = 0.75f)),
        Triple(outlook.firm, stringResource(Res.string.stats_outlook_longer), primary),
    )
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Heading(stringResource(Res.string.stats_outlook))
            Forecast(outlook.perDay)
            // One full bar and two zeros tell nothing: it waits until there is something to compare.
            if (outlook.settling + outlook.firm == 0) return@Column
            Spacer(Modifier.height(4.dp))
            Heading(stringResource(Res.string.stats_outlook_firm))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                for ((count, _, color) in parts) if (count > 0) Box(Modifier.weight(count.toFloat()).height(12.dp).background(color, RoundedCornerShape(4.dp)))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                for ((count, label, color) in parts) Part(number(count.toLong()), label, color, Modifier.weight(1f))
            }
            Text(stringResource(Res.string.stats_outlook_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })

@Composable
private fun Part(count: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            Text(count, style = MaterialTheme.typography.titleMedium)
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
