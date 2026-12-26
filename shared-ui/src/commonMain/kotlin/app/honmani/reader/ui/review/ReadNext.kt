package app.honmani.reader.ui.review

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.library_empty_sample
import app.honmani.reader.sharedui.resources.review_continue_reading
import app.honmani.reader.sharedui.resources.review_go_to_library
import org.jetbrains.compose.resources.stringResource

/** What a review with nothing (more) to do offers next: back to reading. */
sealed interface ReadNext {
    /** The book read last, still being read. */
    data class Continue(val bookId: Long, val title: String) : ReadNext

    /** No book yet: the sample book, as the empty library offers. */
    data object Sample : ReadNext

    /** Books, none being read: the library. */
    data object Library : ReadNext
}

/** "Continue reading …", "Read the sample book" or "Go to Library". */
@Composable
fun ReadNextButton(next: ReadNext, onClick: (ReadNext) -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = { onClick(next) }, modifier = modifier) {
        Text(
            when (next) {
                is ReadNext.Continue -> stringResource(Res.string.review_continue_reading, next.title)
                ReadNext.Sample -> stringResource(Res.string.library_empty_sample)
                ReadNext.Library -> stringResource(Res.string.review_go_to_library)
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
