package app.honmani.reader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.library_shelf_books
import app.honmani.reader.sharedui.resources.library_shelf_manga
import app.honmani.reader.sharedui.resources.nav_progress
import app.honmani.reader.sharedui.resources.nav_settings
import app.honmani.reader.sharedui.resources.nav_words
import app.honmani.reader.sharedui.resources.review_nav_badge
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The home screen's sections, switched with the bar at the bottom (within thumb reach), or at
 * the side in landscape ([HomeNavigationRail]), in bar order: most used first.
 */
enum class HomeTab(
    val label: StringResource,
    val vector: ImageVector? = null,
    /**
     * A kanji drawn as the icon: 本 (book) for the library (漫, from 漫画, on its manga side), 語 (from 単語, word) for words, 進
     * (from 進歩, progress) for progress.
     */
    val glyph: String? = null,
) {
    LIBRARY(Res.string.library_shelf_books, glyph = "本"),
    WORDS(Res.string.nav_words, glyph = "語"),
    PROGRESS(Res.string.nav_progress, glyph = "進"),
    SETTINGS(Res.string.nav_settings, vector = Icons.Filled.Settings),
}

@Composable
private fun HomeTab.TabIcon(manga: Boolean) {
    val glyph = if (this == HomeTab.LIBRARY && manga) MANGA_GLYPH else glyph
    if (glyph != null) {
        // Icon-sized whatever the font size, like the drawn icons beside it.
        val size = with(LocalDensity.current) { GLYPH_SIZE.toSp() }
        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            // Noto Sans CJK (Pixels) is 1.45 times as high as its glyphs whatever the line height:
            // unbounded, or the box cuts the kanji off at the bottom.
            Text(
                glyph,
                style = LocalTextStyle.current.copy(
                    fontSize = size,
                    lineHeight = size,
                    fontWeight = FontWeight.Medium,
                ).ja(),
                modifier = Modifier.wrapContentSize(unbounded = true),
            )
        }
    } else {
        Icon(rememberVectorPainter(vector!!), contentDescription = null)
    }
}

/**
 * A plain dot for [dot], or for a [count] above 0 (the words due for review, say): the dot says
 * "something is waiting", the Review page says how much. TalkBack still reads the count.
 */
@Composable
private fun TabBadge(dot: Boolean, count: Int) {
    if (count > 0) {
        val description = pluralStringResource(Res.plurals.review_nav_badge, count, count)
        Badge(modifier = Modifier.semantics { contentDescription = description })
    } else if (dot) {
        Badge()
    }
}

/**
 * The tab's name; with a [count] TalkBack reads it too, as the item clears the icon's (and so the
 * badge's) semantics when it has a label.
 */
@Composable
private fun TabLabel(tab: HomeTab, count: Int, manga: Boolean) {
    val label = stringResource(if (tab == HomeTab.LIBRARY && manga) Res.string.library_shelf_manga else tab.label)
    val description = if (count > 0) "$label, ${pluralStringResource(Res.plurals.review_nav_badge, count, count)}" else null
    // Four labels share the bar's width: past 130% text size they broke mid-word ("Progre/ss"), so the
    // labels stop growing there (the icons and every other text keep following the system size).
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, LABEL_MAX_FONT_SCALE))) {
        Text(
            label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
        )
    }
}

/**
 * [badges]: tabs with something new, marked with a dot (dictionary updates don't count: they
 * show quietly on the Dictionaries page). [counts]: a
 * dot on a tab with a count above 0, announced with the number. The library's tab is named after the side it
 * opens on: [manga] or books.
 */
@Composable
fun HomeNavigationBar(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    manga: Boolean,
    badges: Set<HomeTab> = emptySet(),
    counts: Map<HomeTab, Int> = emptyMap(),
) {
    NavigationBar {
        // A little inset at both ends, so the outer labels don't sit at the screen edge.
        Spacer(modifier = Modifier.width(EDGE_INSET))
        for (tab in HomeTab.entries) {
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = {
                    BadgedBox(badge = { TabBadge(tab in badges, counts[tab] ?: 0) }) {
                        tab.TabIcon(manga)
                    }
                },
                label = { TabLabel(tab, counts[tab] ?: 0, manga) },
            )
        }
        Spacer(modifier = Modifier.width(EDGE_INSET))
    }
}

/**
 * The tabs at the side, for landscape: a bar at the bottom took a quarter of a phone's height
 * there. Centred top to bottom, so the thumb reaches every tab.
 */
@Composable
fun HomeNavigationRail(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    manga: Boolean,
    badges: Set<HomeTab> = emptySet(),
    counts: Map<HomeTab, Int> = emptyMap(),
) {
    NavigationRail {
        // In the middle for the thumbs that hold a tablet; on top, beside the page's own tabs, for a mouse.
        if (LocalPlatformActions.current.isDesktop) Spacer(Modifier.height(4.dp)) else Spacer(modifier = Modifier.weight(1f))
        for (tab in HomeTab.entries) {
            NavigationRailItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = {
                    BadgedBox(badge = { TabBadge(tab in badges, counts[tab] ?: 0) }) {
                        tab.TabIcon(manga)
                    }
                },
                label = { TabLabel(tab, counts[tab] ?: 0, manga) },
            )
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

private const val LABEL_MAX_FONT_SCALE = 1.3f

private val EDGE_INSET = 16.dp

private const val MANGA_GLYPH = "漫"

private val GLYPH_SIZE = 21.dp
