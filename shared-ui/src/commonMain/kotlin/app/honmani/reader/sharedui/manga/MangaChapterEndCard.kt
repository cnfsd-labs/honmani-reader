/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.manga_back_to_series
import app.honmani.reader.sharedui.resources.manga_before_this
import app.honmani.reader.sharedui.resources.manga_chapter_begins
import app.honmani.reader.sharedui.resources.manga_chapter_finished
import app.honmani.reader.sharedui.resources.manga_next_chapter
import app.honmani.reader.sharedui.resources.manga_no_more_chapters
import app.honmani.reader.sharedui.resources.manga_no_more_chapters_details
import app.honmani.reader.sharedui.resources.manga_open_mihon
import app.honmani.reader.sharedui.resources.manga_previous_chapter
import app.honmani.reader.sharedui.resources.manga_stay
import app.honmani.reader.sharedui.resources.manga_turn_back
import app.honmani.reader.sharedui.resources.manga_turn_on
import app.honmani.reader.sharedui.resources.manga_up_next
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Shown after the last page: the next chapter, or where to get one. */
@Composable
internal fun ChapterEndCard(
    endState: ChapterEndState,
    mihonInstalled: Boolean,
    eInk: Boolean,
    onNextChapter: (MangaChapter) -> Unit,
    onOpenMihon: () -> Unit,
    onBackToSeries: () -> Unit,
    onStay: (() -> Unit)? = null,
    /** What else goes on to the next chapter, below its button. */
    turnOn: StringResource = Res.string.manga_turn_on,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            when (endState) {
                is ChapterEndState.NextChapterAvailable -> {
                    Text(
                        text = stringResource(Res.string.manga_chapter_finished),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(Res.string.manga_up_next, endState.chapter.title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { onNextChapter(endState.chapter) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(Res.string.manga_next_chapter))
                    }
                    Text(
                        text = stringResource(turnOn),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ChapterEndState.NoMoreDownloadedChapters -> {
                    Text(
                        text = stringResource(Res.string.manga_no_more_chapters),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(Res.string.manga_no_more_chapters_details),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (mihonInstalled) {
                        Button(
                            onClick = onOpenMihon,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(Res.string.manga_open_mihon))
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onBackToSeries,
                    // The usual ones break the words on a phone.
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(Res.string.manga_back_to_series))
                }
                if (onStay != null) {
                    TextButton(
                        onClick = onStay,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(Res.string.manga_stay))
                    }
                }
            }
        }
    }
}

/** Shown before the first page: the chapter that came before. */
@Composable
internal fun ChapterStartCard(previous: MangaChapter, eInk: Boolean, onPrevious: () -> Unit, onStay: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            Text(stringResource(Res.string.manga_chapter_begins), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = stringResource(Res.string.manga_before_this, previous.title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onPrevious, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.manga_previous_chapter)) }
            Text(
                text = stringResource(Res.string.manga_turn_back),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onStay) { Text(stringResource(Res.string.manga_stay)) }
        }
    }
}
