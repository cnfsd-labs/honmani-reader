package app.honmani.reader.sharedui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.fonts.FontCatalog
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.about_android_libraries
import app.honmani.reader.sharedui.resources.about_android_libraries_details
import app.honmani.reader.sharedui.resources.about_aozora
import app.honmani.reader.sharedui.resources.about_aozora_details
import app.honmani.reader.sharedui.resources.about_aozora_difficulty
import app.honmani.reader.sharedui.resources.about_aozora_difficulty_details
import app.honmani.reader.sharedui.resources.about_built_with
import app.honmani.reader.sharedui.resources.about_comic_text_detector
import app.honmani.reader.sharedui.resources.about_comic_text_detector_details
import app.honmani.reader.sharedui.resources.about_copyright
import app.honmani.reader.sharedui.resources.about_downloads
import app.honmani.reader.sharedui.resources.about_downloads_details
import app.honmani.reader.sharedui.resources.about_examples
import app.honmani.reader.sharedui.resources.about_examples_details
import app.honmani.reader.sharedui.resources.about_fonts
import app.honmani.reader.sharedui.resources.about_fonts_details
import app.honmani.reader.sharedui.resources.about_free_software
import app.honmani.reader.sharedui.resources.about_fsrs
import app.honmani.reader.sharedui.resources.about_fsrs_details
import app.honmani.reader.sharedui.resources.about_desktop_runtime
import app.honmani.reader.sharedui.resources.about_desktop_runtime_details
import app.honmani.reader.sharedui.resources.about_jna
import app.honmani.reader.sharedui.resources.about_jna_details
import app.honmani.reader.sharedui.resources.about_licence
import app.honmani.reader.sharedui.resources.about_licence_details
import app.honmani.reader.sharedui.resources.about_manga_ocr
import app.honmani.reader.sharedui.resources.about_manga_ocr_details
import app.honmani.reader.sharedui.resources.about_mihon_backup
import app.honmani.reader.sharedui.resources.about_mihon_backup_details
import app.honmani.reader.sharedui.resources.about_ndlocr_lite
import app.honmani.reader.sharedui.resources.about_ndlocr_lite_details
import app.honmani.reader.sharedui.resources.about_onnx_runtime
import app.honmani.reader.sharedui.resources.about_onnx_runtime_details
import app.honmani.reader.sharedui.resources.about_pdfbox
import app.honmani.reader.sharedui.resources.about_pdfbox_details
import app.honmani.reader.sharedui.resources.about_privacy_policy
import app.honmani.reader.sharedui.resources.about_privacy_policy_details
import app.honmani.reader.sharedui.resources.about_radicals
import app.honmani.reader.sharedui.resources.about_radicals_details
import app.honmani.reader.sharedui.resources.about_sample_book
import app.honmani.reader.sharedui.resources.about_sample_book_details
import app.honmani.reader.sharedui.resources.about_sounds
import app.honmani.reader.sharedui.resources.about_sounds_details
import app.honmani.reader.sharedui.resources.about_source
import app.honmani.reader.sharedui.resources.about_title
import app.honmani.reader.sharedui.resources.about_ttu
import app.honmani.reader.sharedui.resources.about_ttu_details
import app.honmani.reader.sharedui.resources.about_ttu_libraries
import app.honmani.reader.sharedui.resources.about_ttu_libraries_details
import app.honmani.reader.sharedui.resources.about_unihan
import app.honmani.reader.sharedui.resources.about_unihan_details
import app.honmani.reader.sharedui.resources.about_webview2
import app.honmani.reader.sharedui.resources.about_webview2_details
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.settings_version
import app.honmani.reader.sharedui.theme.MotionSpinner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * Shared About Honmani screen: CNFSD Labs GPL-3.0-or-later notice, source & privacy policy links,
 * and open-source / model attribution with full licence viewer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedAboutScreen(
    onBack: () -> Unit,
    version: String = "1.0",
    modifier: Modifier = Modifier,
) {
    val actions = LocalPlatformActions.current
    var openLicence by rememberSaveable { mutableStateOf<SharedLicence?>(null) }

    val activeLicence = openLicence
    if (activeLicence != null) {
        SharedLicenceViewerScreen(
            licence = activeLicence,
            onBack = { openLicence = null },
            modifier = modifier,
        )
        return
    }

    PlatformBackHandler(enabled = true, onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.about_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "header") {
                Text(
                    text = stringResource(Res.string.settings_version, version) + "\n" +
                        stringResource(Res.string.about_copyright),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Text(
                    text = stringResource(Res.string.about_free_software),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            item(key = "gpl") {
                AboutEntry(
                    title = stringResource(Res.string.about_licence),
                    details = stringResource(Res.string.about_licence_details),
                    onClick = { openLicence = SharedLicence.GPL_3_0 },
                )
            }
            item(key = "source") {
                AboutEntry(
                    title = stringResource(Res.string.about_source),
                    details = SHARED_SOURCE_URL.removePrefix("https://"),
                    onClick = { actions.openExternalUrl(SHARED_SOURCE_URL) },
                )
            }
            item(key = "privacy") {
                AboutEntry(
                    title = stringResource(Res.string.about_privacy_policy),
                    details = stringResource(Res.string.about_privacy_policy_details),
                    onClick = { actions.openExternalUrl(SHARED_PRIVACY_POLICY_URL) },
                )
            }

            item(key = "built_with") {
                AboutSectionHeading(stringResource(Res.string.about_built_with))
            }
            item(key = "ttu") {
                AboutEntry(
                    title = stringResource(Res.string.about_ttu),
                    details = stringResource(Res.string.about_ttu_details),
                    onClick = { openLicence = SharedLicence.TTU },
                )
            }
            item(key = "ttu_libraries") {
                AboutEntry(
                    title = stringResource(Res.string.about_ttu_libraries),
                    details = stringResource(Res.string.about_ttu_libraries_details),
                    onClick = { openLicence = SharedLicence.TTU_LIBRARIES },
                )
            }
            item(key = "core_libraries") {
                AboutEntry(
                    title = stringResource(Res.string.about_android_libraries),
                    details = stringResource(Res.string.about_android_libraries_details),
                    onClick = { openLicence = SharedLicence.APACHE_2_0 },
                )
            }
            item(key = "unihan") {
                AboutEntry(
                    title = stringResource(Res.string.about_unihan),
                    details = stringResource(Res.string.about_unihan_details),
                    onClick = { openLicence = SharedLicence.UNICODE },
                )
            }
            item(key = "radicals") {
                AboutEntry(
                    title = stringResource(Res.string.about_radicals),
                    details = stringResource(Res.string.about_radicals_details),
                    onClick = { actions.openExternalUrl(EDRDG_LICENCE_URL) },
                )
            }
            item(key = "examples") {
                AboutEntry(
                    title = stringResource(Res.string.about_examples),
                    details = stringResource(Res.string.about_examples_details),
                    onClick = { actions.openExternalUrl(TATOEBA_LICENCE_URL) },
                )
            }
            item(key = "onnx") {
                AboutEntry(
                    title = stringResource(Res.string.about_onnx_runtime),
                    details = stringResource(Res.string.about_onnx_runtime_details),
                    onClick = { openLicence = SharedLicence.MIT },
                )
            }
            item(key = "ndlocr") {
                AboutEntry(
                    title = stringResource(Res.string.about_ndlocr_lite),
                    details = stringResource(Res.string.about_ndlocr_lite_details),
                    onClick = { openLicence = SharedLicence.CC_BY_4_0 },
                )
            }
            item(key = "comic_detector") {
                AboutEntry(
                    title = stringResource(Res.string.about_comic_text_detector),
                    details = stringResource(Res.string.about_comic_text_detector_details),
                    onClick = { openLicence = SharedLicence.GPL_3_0 },
                )
            }
            item(key = "manga_ocr") {
                AboutEntry(
                    title = stringResource(Res.string.about_manga_ocr),
                    details = stringResource(Res.string.about_manga_ocr_details),
                    onClick = { openLicence = SharedLicence.APACHE_2_0 },
                )
            }
            item(key = "pdfbox") {
                AboutEntry(
                    title = stringResource(Res.string.about_pdfbox),
                    details = stringResource(Res.string.about_pdfbox_details),
                    onClick = { openLicence = SharedLicence.APACHE_2_0 },
                )
            }
            item(key = "webview2") {
                AboutEntry(
                    title = stringResource(Res.string.about_webview2),
                    details = stringResource(Res.string.about_webview2_details),
                    onClick = { openLicence = SharedLicence.WEBVIEW2 },
                )
            }
            item(key = "desktop_runtime") {
                AboutEntry(
                    title = stringResource(Res.string.about_desktop_runtime),
                    details = stringResource(Res.string.about_desktop_runtime_details),
                    onClick = { actions.openExternalUrl(NOTICES_URL) },
                )
            }
            item(key = "jna") {
                AboutEntry(
                    title = stringResource(Res.string.about_jna),
                    details = stringResource(Res.string.about_jna_details),
                    onClick = { openLicence = SharedLicence.APACHE_2_0 },
                )
            }
            item(key = "mihon") {
                AboutEntry(
                    title = stringResource(Res.string.about_mihon_backup),
                    details = stringResource(Res.string.about_mihon_backup_details),
                    onClick = { openLicence = SharedLicence.APACHE_2_0 },
                )
            }
            item(key = "fsrs") {
                AboutEntry(
                    title = stringResource(Res.string.about_fsrs),
                    details = stringResource(Res.string.about_fsrs_details),
                    onClick = { actions.openExternalUrl(FSRS_URL) },
                )
            }

            item(key = "downloads_heading") {
                AboutSectionHeading(stringResource(Res.string.about_downloads))
                Text(
                    text = stringResource(Res.string.about_downloads_details),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(DictionaryCatalog.dictionaries, key = { it.id }) { dict ->
                ListItem(
                    headlineContent = { Text(dict.name) },
                    supportingContent = { Text(dict.license) },
                )
            }
            item(key = "fonts") {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.about_fonts)) },
                    supportingContent = {
                        Text(
                            stringResource(
                                Res.string.about_fonts_details,
                                FontCatalog.fonts.joinToString(", ") { it.name },
                            ),
                        )
                    },
                )
            }
            item(key = "sounds") {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.about_sounds)) },
                    supportingContent = { Text(stringResource(Res.string.about_sounds_details)) },
                )
            }
            item(key = "aozora") {
                AboutEntry(
                    title = stringResource(Res.string.about_aozora),
                    details = stringResource(Res.string.about_aozora_details),
                    onClick = { actions.openExternalUrl(AOZORA_LICENCE_URL) },
                )
            }
            item(key = "aozora_difficulty") {
                AboutEntry(
                    title = stringResource(Res.string.about_aozora_difficulty),
                    details = stringResource(Res.string.about_aozora_difficulty_details),
                    onClick = { actions.openExternalUrl(CC_BY_SA_LICENCE_URL) },
                )
            }
            item(key = "sample_book") {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.about_sample_book)) },
                    supportingContent = { Text(stringResource(Res.string.about_sample_book_details)) },
                )
            }
        }
    }
}

@Composable
private fun AboutSectionHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun AboutEntry(
    title: String,
    details: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(details) },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharedLicenceViewerScreen(
    licence: SharedLicence,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    val paragraphs by produceState<List<String>?>(initialValue = null, licence) {
        value = withContext(Dispatchers.IO) {
            SharedLicenceData.paragraphs(SharedLicenceData.loadText(licence))
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(licence.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val list = paragraphs
        if (list == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                MotionSpinner()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
            ) {
                items(list) { paragraph ->
                    Text(
                        text = paragraph,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
            }
        }
    }
}

const val SHARED_SOURCE_URL = "https://github.com/cnfsd-labs/honmani-reader"
const val SHARED_PRIVACY_POLICY_URL = "https://cnfsd-labs.github.io/honmani-reader/privacy-policy.html"
private const val NOTICES_URL = "$SHARED_SOURCE_URL/blob/main/THIRD_PARTY_NOTICES.md"
private const val TATOEBA_LICENCE_URL = "https://creativecommons.org/licenses/by/2.0/fr/"
private const val CC_BY_SA_LICENCE_URL = "https://creativecommons.org/licenses/by-sa/4.0/"
private const val AOZORA_LICENCE_URL = "https://creativecommons.org/licenses/by/4.0/"
private const val EDRDG_LICENCE_URL = "https://www.edrdg.org/edrdg/licence.html"
private const val FSRS_URL = "https://github.com/open-spaced-repetition/fsrs4anki"
