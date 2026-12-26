package app.honmani.reader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The top of Library, Words and Progress: their pages as tabs, right below the status bar. No title, the bottom bar names the tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageTabRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Surface(color = TabRowDefaults.primaryContainerColor, modifier = modifier) {
        // Spread over a wide window they would be far apart.
        Box(contentAlignment = Alignment.BottomStart, modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            HorizontalDivider()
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
}

private val TAB_WIDTH = 200.dp
