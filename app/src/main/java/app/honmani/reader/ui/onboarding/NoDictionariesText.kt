package app.honmani.reader.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.R
import app.honmani.reader.ui.dictionaries.DictionariesViewModel

/**
 * What the lookup panel and the search say while no dictionary can answer: that none is installed,
 * or, right after the first start, that they are still being downloaded (the first tap in the sample
 * book often comes before the first dictionary is done).
 */
@Composable
fun noDictionariesText(dictionaries: DictionariesViewModel = viewModel(factory = DictionariesViewModel.Factory)): String {
    val state by dictionaries.uiState.collectAsStateWithLifecycle()
    return stringResource(
        if (StarterPackState.isDownloading(state)) R.string.lookup_dictionaries_downloading else R.string.lookup_no_dictionaries,
    )
}
