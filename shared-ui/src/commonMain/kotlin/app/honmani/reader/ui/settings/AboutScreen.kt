package app.honmani.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.about_ambience
import app.honmani.reader.sharedui.resources.about_ambience_details
import app.honmani.reader.sharedui.resources.about_android_libraries
import app.honmani.reader.sharedui.resources.about_android_libraries_details
import app.honmani.reader.sharedui.resources.about_aozora
import app.honmani.reader.sharedui.resources.about_aozora_details
import app.honmani.reader.sharedui.resources.about_aozora_difficulty
import app.honmani.reader.sharedui.resources.about_aozora_difficulty_details
import app.honmani.reader.sharedui.resources.about_built_with
import app.honmani.reader.sharedui.resources.about_cc_by_4_0
import app.honmani.reader.sharedui.resources.about_comic_text_detector
import app.honmani.reader.sharedui.resources.about_comic_text_detector_details
import app.honmani.reader.sharedui.resources.about_copyright
import app.honmani.reader.sharedui.resources.about_desktop_runtime
import app.honmani.reader.sharedui.resources.about_desktop_runtime_details
import app.honmani.reader.sharedui.resources.about_downloads
import app.honmani.reader.sharedui.resources.about_downloads_details
import app.honmani.reader.sharedui.resources.about_examples
import app.honmani.reader.sharedui.resources.about_examples_details
import app.honmani.reader.sharedui.resources.about_fonts
import app.honmani.reader.sharedui.resources.about_fonts_details
import app.honmani.reader.sharedui.resources.about_free_software
import app.honmani.reader.sharedui.resources.about_fsrs
import app.honmani.reader.sharedui.resources.about_fsrs_details
import app.honmani.reader.sharedui.resources.about_jna
import app.honmani.reader.sharedui.resources.about_jna_details
import app.honmani.reader.sharedui.resources.about_licence
import app.honmani.reader.sharedui.resources.about_licence_details
import app.honmani.reader.sharedui.resources.about_licence_missing
import app.honmani.reader.sharedui.resources.about_manga_ocr
import app.honmani.reader.sharedui.resources.about_manga_ocr_details
import app.honmani.reader.sharedui.resources.about_mihon_schema
import app.honmani.reader.sharedui.resources.about_mihon_schema_details
import app.honmani.reader.sharedui.resources.about_mit
import app.honmani.reader.sharedui.resources.about_ndlocr
import app.honmani.reader.sharedui.resources.about_ndlocr_details
import app.honmani.reader.sharedui.resources.about_onnxruntime
import app.honmani.reader.sharedui.resources.about_onnxruntime_details
import app.honmani.reader.sharedui.resources.about_open_link
import app.honmani.reader.sharedui.resources.about_pdfbox
import app.honmani.reader.sharedui.resources.about_pdfbox_details
import app.honmani.reader.sharedui.resources.about_privacy_policy
import app.honmani.reader.sharedui.resources.about_privacy_policy_details
import app.honmani.reader.sharedui.resources.about_protobuf
import app.honmani.reader.sharedui.resources.about_protobuf_details
import app.honmani.reader.sharedui.resources.about_radicals
import app.honmani.reader.sharedui.resources.about_radicals_details
import app.honmani.reader.sharedui.resources.about_read_licence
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
import app.honmani.reader.sharedui.resources.about_webview2_lib
import app.honmani.reader.sharedui.resources.about_webview2_lib_details
import app.honmani.reader.sharedui.resources.about_recordings
import app.honmani.reader.sharedui.resources.about_recordings_details
import app.honmani.reader.sharedui.resources.about_zstd
import app.honmani.reader.sharedui.resources.about_zstd_details
import app.honmani.reader.sharedui.resources.settings_version
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.theme.MotionSpinner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A licence text in the app's assets. */
enum class LicenceText(val title: StringResource, val asset: String, /** Where to read it if the asset is missing. */ val url: String) {
    GPL(Res.string.about_licence, "licenses/gpl-3.0.txt", "https://www.gnu.org/licenses/gpl-3.0.html"),
    TTU(Res.string.about_ttu, "licenses/ttu.txt", "https://github.com/ttu-ttu/ebook-reader/blob/main/LICENSE"),

    /** Written by the build from ttu's bundle (see `BuildTtuTask`). */
    TTU_LIBRARIES(Res.string.about_ttu_libraries, "licenses/ttu-libraries.txt", "https://github.com/ttu-ttu/ebook-reader"),
    APACHE(Res.string.about_android_libraries, "licenses/apache-2.0.txt", "https://www.apache.org/licenses/LICENSE-2.0"),
    PROTOBUF(Res.string.about_protobuf, "licenses/protobuf.txt", "https://github.com/protocolbuffers/protobuf/blob/main/LICENSE"),
    UNICODE(Res.string.about_unihan, "licenses/unicode.txt", "https://www.unicode.org/license.txt"),
    CC_BY_4_0(Res.string.about_cc_by_4_0, "licenses/cc-by-4.0.txt", "https://creativecommons.org/licenses/by/4.0/"),
    MIT(Res.string.about_mit, "licenses/mit.txt", "https://opensource.org/licenses/MIT"),
    WEBVIEW2(Res.string.about_webview2, "licenses/webview2.txt", "https://learn.microsoft.com/en-us/microsoft-edge/webview2/"),
    ZSTD(Res.string.about_zstd, "licenses/zstd.txt", "https://github.com/luben/zstd-jni/blob/master/LICENSE"),
    ;

    companion object {
        private val BLANK_LINE = Regex("\n[ \t]*\n")

        /** The paragraphs of a plain-text licence, with its hard line breaks joined for a phone screen. */
        fun paragraphs(text: String): List<String> =
            text.replace("\r\n", "\n")
                .split(BLANK_LINE)
                .map { paragraph -> paragraph.lines().joinToString(" ") { it.trim() }.trim() }
                .filter { it.isNotEmpty() }
    }
}

/**
 * About Honmani: copyright, the GPL notice (no warranty, where the licence and the source are),
 * and the credits for what Honmani is built with and downloads. Reached from Settings, which is
 * the "prominent item" GPL-3.0 asks of interactive programs for their legal notices.
 */
@Composable
fun AboutScreen(version: String, onBack: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<LicenceText?>(null) }
    val text = open
    if (text != null) {
        LicenceTextScreen(text, onBack = { open = null })
        return
    }
    PlatformBackHandler(onBack = onBack)
    val actions = LocalPlatformActions.current
    val messages = rememberMessages()
    Scaffold(topBar = { HonmaniTopAppBar(title = stringResource(Res.string.about_title), onBack = onBack) }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    text = stringResource(Res.string.settings_version, version) + "\n" + stringResource(Res.string.about_copyright),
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
            item {
                Entry(Res.string.about_licence, stringResource(Res.string.about_licence_details), Res.string.about_read_licence) { open = LicenceText.GPL }
            }
            item {
                Entry(Res.string.about_source, SOURCE_URL.removePrefix("https://")) { actions.openExternalUrl(SOURCE_URL) }
            }
            item {
                Entry(Res.string.about_privacy_policy, stringResource(Res.string.about_privacy_policy_details)) {
                    actions.openExternalUrl(PRIVACY_POLICY_URL)
                }
            }
            item { Heading(Res.string.about_built_with) }
            item { Entry(Res.string.about_ttu, stringResource(Res.string.about_ttu_details), Res.string.about_read_licence) { open = LicenceText.TTU } }
            item {
                Entry(Res.string.about_ttu_libraries, stringResource(Res.string.about_ttu_libraries_details), Res.string.about_read_licence) {
                    open = LicenceText.TTU_LIBRARIES
                }
            }
            item {
                Entry(Res.string.about_android_libraries, stringResource(Res.string.about_android_libraries_details), Res.string.about_read_licence) {
                    open = LicenceText.APACHE
                }
            }
            item {
                Entry(Res.string.about_protobuf, stringResource(Res.string.about_protobuf_details), Res.string.about_read_licence) {
                    open = LicenceText.PROTOBUF
                }
            }
            item {
                Entry(Res.string.about_unihan, stringResource(Res.string.about_unihan_details), Res.string.about_read_licence) {
                    open = LicenceText.UNICODE
                }
            }
            item {
                Entry(Res.string.about_radicals, stringResource(Res.string.about_radicals_details)) {
                    actions.openExternalUrl(EDRDG_LICENCE_URL)
                }
            }
            item {
                Entry(Res.string.about_fsrs, stringResource(Res.string.about_fsrs_details)) {
                    actions.openExternalUrl(FSRS_URL)
                }
            }
            item {
                Entry(Res.string.about_examples, stringResource(Res.string.about_examples_details)) {
                    actions.openExternalUrl(TATOEBA_LICENCE_URL)
                }
            }
            item {
                Entry(Res.string.about_recordings, stringResource(Res.string.about_recordings_details)) {
                    actions.openExternalUrl(CC_BY_LICENCE_URL)
                }
            }
            item {
                Entry(Res.string.about_zstd, stringResource(Res.string.about_zstd_details), Res.string.about_read_licence) {
                    open = LicenceText.ZSTD
                }
            }
            item {
                Entry(Res.string.about_onnxruntime, stringResource(Res.string.about_onnxruntime_details), Res.string.about_read_licence) {
                    open = LicenceText.MIT
                }
            }
            item {
                Entry(Res.string.about_ndlocr, stringResource(Res.string.about_ndlocr_details), Res.string.about_read_licence) {
                    open = LicenceText.CC_BY_4_0
                }
            }
            item {
                Entry(Res.string.about_comic_text_detector, stringResource(Res.string.about_comic_text_detector_details), Res.string.about_read_licence) {
                    open = LicenceText.GPL
                }
            }
            item {
                Entry(Res.string.about_manga_ocr, stringResource(Res.string.about_manga_ocr_details), Res.string.about_read_licence) {
                    open = LicenceText.APACHE
                }
            }
            item {
                Entry(Res.string.about_pdfbox, stringResource(Res.string.about_pdfbox_details), Res.string.about_read_licence) {
                    open = LicenceText.APACHE
                }
            }
            item {
                Entry(Res.string.about_webview2_lib, stringResource(Res.string.about_webview2_lib_details), Res.string.about_read_licence) {
                    open = LicenceText.WEBVIEW2
                }
            }
            if (actions.isDesktop) {
                item {
                    Entry(Res.string.about_desktop_runtime, stringResource(Res.string.about_desktop_runtime_details)) {
                        actions.openExternalUrl(NOTICES_URL)
                    }
                }
            }
            item {
                Entry(Res.string.about_jna, stringResource(Res.string.about_jna_details), Res.string.about_read_licence) {
                    open = LicenceText.APACHE
                }
            }
            item {
                Entry(Res.string.about_mihon_schema, stringResource(Res.string.about_mihon_schema_details), Res.string.about_read_licence) {
                    open = LicenceText.APACHE
                }
            }
            item { Heading(Res.string.about_downloads) }
            item {
                Text(
                    text = stringResource(Res.string.about_downloads_details),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(DictionaryCatalog.dictionaries, key = { it.id }) { dictionary ->
                ListItem(
                    headlineContent = { Text(dictionary.name) },
                    supportingContent = { Text(dictionary.license) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.about_fonts)) },
                    supportingContent = {
                        Text(stringResource(Res.string.about_fonts_details, FontCatalog.fonts.joinToString(", ") { it.name }))
                    },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.about_sounds)) },
                    supportingContent = { Text(stringResource(Res.string.about_sounds_details)) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.about_ambience)) },
                    supportingContent = { Text(stringResource(Res.string.about_ambience_details)) },
                )
            }
            item {
                Entry(Res.string.about_aozora, stringResource(Res.string.about_aozora_details)) {
                    actions.openExternalUrl(CC_BY_LICENCE_URL)
                }
            }
            item {
                Entry(Res.string.about_aozora_difficulty, stringResource(Res.string.about_aozora_difficulty_details)) {
                    actions.openExternalUrl(CC_BY_SA_LICENCE_URL)
                }
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.about_sample_book)) },
                    supportingContent = { Text(stringResource(Res.string.about_sample_book_details)) },
                )
            }
        }
    }
}

@Composable
private fun Heading(title: StringResource) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).semantics { heading() },
    )
}

@Composable
private fun Entry(
    title: StringResource,
    details: String,
    onClickLabel: StringResource = Res.string.about_open_link,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(details) },
        modifier = Modifier.clickable(onClickLabel = stringResource(onClickLabel), role = Role.Button, onClick = onClick),
    )
}

/** A licence text, reflowed into paragraphs. */
@Composable
private fun LicenceTextScreen(text: LicenceText, onBack: () -> Unit) {
    PlatformBackHandler(onBack = onBack)
    val container = LocalHonmaniContainer.current
    val missing = stringResource(Res.string.about_licence_missing, text.url)
    val paragraphs by produceState<List<String>?>(null, text) {
        value = withContext(Dispatchers.IO) {
            runCatching { container.openAsset(text.asset)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty() }
                .map(LicenceText::paragraphs)
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: listOf(missing)
        }
    }
    Scaffold(topBar = { HonmaniTopAppBar(title = stringResource(text.title), onBack = onBack) }) { padding ->
        val list = paragraphs
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { MotionSpinner() }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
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

/** Where Honmani's source is published, as GPL-3.0 asks. */
const val SOURCE_URL = "https://github.com/cnfsd-labs/honmani-reader"

/** The published privacy policy (`docs/privacy-policy.md`, served by GitHub Pages); the Play listing links the same page. */
const val PRIVACY_POLICY_URL = "https://cnfsd-labs.github.io/honmani-reader/privacy-policy.html"

private const val TATOEBA_LICENCE_URL = "https://creativecommons.org/licenses/by/2.0/fr/"
private const val CC_BY_SA_LICENCE_URL = "https://creativecommons.org/licenses/by-sa/4.0/"
private const val CC_BY_LICENCE_URL = "https://creativecommons.org/licenses/by/4.0/"
private const val EDRDG_LICENCE_URL = "https://www.edrdg.org/edrdg/licence.html"
/** The notices of what only the Windows app brings along. */
private const val NOTICES_URL = "https://github.com/cnfsd-labs/honmani-reader/blob/main/THIRD_PARTY_NOTICES.md"
private const val FSRS_URL = "https://github.com/open-spaced-repetition/fsrs4anki"
