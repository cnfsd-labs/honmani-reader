package app.honmani.reader.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.lookup_dictionaries_downloading
import app.honmani.reader.sharedui.resources.lookup_no_dictionaries
import app.honmani.reader.ui.dictionaries.DictionariesViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * What the lookup panel and the search say while no dictionary can answer: that none is installed,
 * or, right after the first start, that they are still being downloaded (the first tap in the sample
 * book often comes before the first dictionary is done).
 */
@Composable
fun noDictionariesText(dictionaries: DictionariesViewModel = viewModel(factory = DictionariesViewModel.factory(LocalHonmaniContainer.current))): String {
    val state by dictionaries.uiState.collectAsStateWithLifecycle()
    return stringResource(
        if (StarterPackState.isDownloading(state)) Res.string.lookup_dictionaries_downloading else Res.string.lookup_no_dictionaries,
    )
}
