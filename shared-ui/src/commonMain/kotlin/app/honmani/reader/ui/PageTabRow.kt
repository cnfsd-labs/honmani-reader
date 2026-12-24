package app.honmani.reader.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp

/** The top of Library, Words and Progress: their pages as tabs, right below the status bar. No title, the bottom bar names the tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageTabRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Surface(color = TabRowDefaults.primaryContainerColor, modifier = modifier) {
        PrimaryTabRow(selectedTabIndex = selected, modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            labels.forEachIndexed { index, label ->
                Tab(
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    // One line that shrinks at a large font rather than "Milesto…" (two lines break the word).
                    text = {
                        Text(
                            label,
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = LocalTextStyle.current.fontSize),
                        )
                    },
                )
            }
        }
    }
}
