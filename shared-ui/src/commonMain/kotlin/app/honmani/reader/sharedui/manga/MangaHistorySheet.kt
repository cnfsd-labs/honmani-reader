/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaLibrarySnapshot
import app.honmani.reader.data.manga.MangaRead
import app.honmani.reader.data.manga.MangaShelf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.manga_history
import app.honmani.reader.sharedui.resources.manga_history_gone
import app.honmani.reader.sharedui.resources.stats_today
import app.honmani.reader.ui.PullDownSheet
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.jetbrains.compose.resources.stringResource

/** The chapters read last, by day; a tap goes on where one was left. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MangaHistorySheet(library: MangaLibrarySnapshot, dataDir: File, onOpen: (MangaRead) -> Unit, onDismiss: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val days = remember(library) { MangaShelf.history(library).groupBy { Instant.ofEpochMilli(it.chapter.readAt).atZone(zone).toLocalDate() } }
    PullDownSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(Res.string.manga_history),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                for ((day, reads) in days) {
                    item(key = "day-$day") {
                        Text(
                            text = if (day == today) stringResource(Res.string.stats_today) else day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(reads, key = { "${it.series.seriesId}/${it.chapter.canonicalChapterKey}" }) { read ->
                        val here = read.chapter.isDownloaded
                        ListItem(
                            leadingContent = { Box(Modifier.width(40.dp)) { MangaCover(read.series, dataDir, corner = 4) } },
                            headlineContent = { Text(read.series.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                val place = if (here) formatChapterStatus(read.chapter) else stringResource(Res.string.manga_history_gone)
                                Text("${read.chapter.title} · $place", maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .alpha(if (here) 1f else 0.6f)
                                .clickable(enabled = here, role = Role.Button) { onOpen(read) },
                        )
                    }
                }
            }
        }
    }
}
