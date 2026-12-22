package app.honmani.reader.ui.words

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.how_ignored_body
import app.honmani.reader.sharedui.resources.how_ignored_title
import app.honmani.reader.sharedui.resources.how_marks_body
import app.honmani.reader.sharedui.resources.how_marks_title
import app.honmani.reader.sharedui.resources.how_review_body
import app.honmani.reader.sharedui.resources.how_review_title
import app.honmani.reader.sharedui.resources.how_saved_body
import app.honmani.reader.sharedui.resources.how_saved_title
import app.honmani.reader.sharedui.resources.how_starred_body
import app.honmani.reader.sharedui.resources.how_starred_title
import app.honmani.reader.sharedui.resources.how_steps_body
import app.honmani.reader.sharedui.resources.how_steps_title
import app.honmani.reader.sharedui.resources.how_title
import app.honmani.reader.ui.HonmaniTopAppBar
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The words explained in plain language: from the menu of the Words page and Settings > Help and about. */
@Composable
fun HowItWorksScreen(onBack: () -> Unit) {
    PlatformBackHandler(onBack = onBack)
    Scaffold(topBar = { HonmaniTopAppBar(title = stringResource(Res.string.how_title), onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Section(Res.string.how_saved_title, Res.string.how_saved_body)
            Section(Res.string.how_steps_title, Res.string.how_steps_body)
            Section(Res.string.how_marks_title, Res.string.how_marks_body)
            Section(Res.string.how_review_title, Res.string.how_review_body)
            Section(Res.string.how_starred_title, Res.string.how_starred_body)
            Section(Res.string.how_ignored_title, Res.string.how_ignored_body)
        }
    }
}

@Composable
private fun Section(title: StringResource, body: StringResource) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
    )
    Text(stringResource(body), style = MaterialTheme.typography.bodyLarge)
}
