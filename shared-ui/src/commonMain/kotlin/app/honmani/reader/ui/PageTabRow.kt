package app.honmani.reader.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

/** The top of Library, Words and Progress: their pages as tabs, right below the status bar. No title, the bottom bar names the tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageTabRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Surface(color = TabRowDefaults.primaryContainerColor, modifier = modifier) {
        // Spread over a wide window they would be far apart.
        BoxWithConstraints(contentAlignment = Alignment.BottomStart, modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            HorizontalDivider()
            // One line that shrinks at a large font rather than "Milesto…" (two lines break the word), all alike.
            val style = MaterialTheme.typography.titleSmall
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val widest = remember(labels, style, density) { labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width } }
            val room = with(density) { minOf(maxWidth / labels.size, TAB_WIDTH).toPx() - TAB_PADDING.toPx() }
            // In pixels: Android makes large letters grow less than small ones.
            val fitting = if (widest > room) style.copy(fontSize = with(density) { (style.fontSize.toPx() * room / widest).toSp() }) else style
            PrimaryTabRow(
                selectedTabIndex = selected,
                containerColor = Color.Transparent,
                divider = {},
                modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.Start).widthIn(max = TAB_WIDTH * labels.size),
            ) {
                labels.forEachIndexed { index, label ->
                    Tab(
                        selected = index == selected,
                        onClick = { onSelect(index) },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = { Text(label, style = fitting, maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
    }
}

private val TAB_WIDTH = 200.dp

/** Left and right of a [Tab]'s text, and a hair for rounding. */
private val TAB_PADDING = 34.dp
