package app.honmani.reader.sharedui.dictionaries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.dictionary.CatalogDictionary
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.ImportStatus
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.dictionaries_title
import app.honmani.reader.sharedui.theme.MotionLinearProgress
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * Shared Dictionaries management screen: installed dictionary enable/reorder/delete, `.zip` import,
 * and one-click starter/catalog dictionary downloads.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedDictionariesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    PlatformBackHandler(enabled = true, onBack = onBack)

    val installed by container.dictionaryRepository.dictionaries.collectAsState(initial = emptyList())
    val imports by container.dictionaryImportScheduler.imports.collectAsState(initial = emptyList())
    var localImportStatus by remember { mutableStateOf<String?>(null) }

    val installedTitles = remember(installed) { installed.map { it.title } }
    val activeCatalogIds = remember(imports) {
        imports.filter { it is ImportStatus.Queued || it is ImportStatus.Running }
            .mapNotNullTo(HashSet()) { it.dictionaryId }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.dictionaries_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val picked = actions.pickBookFile(listOf("zip")) ?: return@launch
                                localImportStatus = "Importing ${picked.name}…"
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val file = picked.localFile ?: run {
                                            val temp = File.createTempFile("honmani_dict_", ".zip")
                                            picked.openStream()?.use { input ->
                                                temp.outputStream().use { input.copyTo(it) }
                                            } ?: error("Could not read file")
                                            temp
                                        }
                                        try {
                                            container.dictionaryImporter.import(file) { p ->
                                                localImportStatus = "Importing ${p.title} (${p.percent}%)…"
                                            }
                                        } finally {
                                            if (picked.localFile == null) file.delete()
                                        }
                                    }
                                }
                                localImportStatus = null
                                result.onSuccess { dict ->
                                    snackbarHostState.showSnackbar("Imported “${dict.title}”.")
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "Could not import dictionary.")
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Import Yomitan .zip")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            localImportStatus?.let { status ->
                item(key = "local_import") {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(status, style = MaterialTheme.typography.bodyMedium)
                            MotionLinearProgress(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (imports.isNotEmpty()) {
                items(imports, key = { it.id }) { status ->
                    ImportStatusCard(
                        status = status,
                        onCancel = { container.dictionaryImportScheduler.cancel(status.id) },
                        onClearFailures = { container.dictionaryImportScheduler.clearFailures() },
                    )
                }
            }

            item(key = "installed_header") {
                Text(
                    text = "Installed (${installed.size})",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            if (installed.isEmpty()) {
                item(key = "installed_empty") {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "No dictionaries installed yet.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Button(
                                onClick = {
                                    DictionaryCatalog.starterPack(japanese = false).forEach { dict ->
                                        if (!DictionaryCatalog.isInstalled(dict, installedTitles)) {
                                            container.dictionaryImportScheduler.download(dict)
                                        }
                                    }
                                },
                            ) {
                                Text("Download starter dictionaries")
                            }
                        }
                    }
                }
            } else {
                items(installed, key = { it.id }) { dict ->
                    InstalledDictionaryRow(
                        dictionary = dict,
                        onToggle = { enabled ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    container.dictionaryRepository.setEnabled(dict.id, enabled)
                                }
                            }
                        },
                        onMoveUp = {
                            scope.launch {
                                withContext(Dispatchers.IO) { container.dictionaryRepository.move(dict.id, -1) }
                            }
                        },
                        onMoveDown = {
                            scope.launch {
                                withContext(Dispatchers.IO) { container.dictionaryRepository.move(dict.id, 1) }
                            }
                        },
                        onDelete = {
                            scope.launch {
                                withContext(Dispatchers.IO) { container.dictionaryRepository.delete(dict.id) }
                            }
                        },
                    )
                }
            }

            item(key = "catalog_header") {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Downloadable dictionaries",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            items(DictionaryCatalog.dictionaries, key = { it.id }) { dict ->
                val isInstalled = DictionaryCatalog.isInstalled(dict, installedTitles)
                val isDownloading = dict.id in activeCatalogIds
                CatalogDictionaryRow(
                    dictionary = dict,
                    installed = isInstalled,
                    downloading = isDownloading,
                    onDownload = { container.dictionaryImportScheduler.download(dict) },
                )
            }
        }
    }
}

@Composable
private fun ImportStatusCard(
    status: ImportStatus,
    onCancel: () -> Unit,
    onClearFailures: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when (status) {
                is ImportStatus.Queued -> {
                    Text("Queued: ${status.dictionaryId ?: "Dictionary"}", style = MaterialTheme.typography.bodyMedium)
                    MotionLinearProgress(modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onCancel) { Text("Cancel") }
                    }
                }
                is ImportStatus.Running -> {
                    val label = status.progress?.let { "Importing ${it.title} (${it.percent}%)" }
                        ?: status.download?.let { "Downloading ${it.name}…" }
                        ?: "Importing…"
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                    val fraction = status.progress?.let { it.percent / 100f }
                        ?: status.download?.takeIf { it.bytesTotal > 0L }?.let {
                            (it.bytesDone.toFloat() / it.bytesTotal.toFloat()).coerceIn(0f, 1f)
                        }
                    if (fraction != null) {
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
                    } else {
                        MotionLinearProgress(modifier = Modifier.fillMaxWidth())
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onCancel) { Text("Cancel") }
                    }
                }
                is ImportStatus.Failed -> {
                    if (!status.cancelled) {
                        Text(
                            text = "Import failed: ${status.detail ?: status.error.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onClearFailures) { Text("Dismiss") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledDictionaryRow(
    dictionary: DictionaryEntity,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(dictionary.title, style = MaterialTheme.typography.titleSmall)
                val counts = buildList {
                    if (dictionary.termCount > 0) add("${dictionary.termCount} terms")
                    if (dictionary.kanjiCount > 0) add("${dictionary.kanjiCount} kanji")
                    if (dictionary.metaCount > 0) add("${dictionary.metaCount} meta")
                }.joinToString(" · ")
                if (counts.isNotEmpty()) {
                    Text(
                        text = counts,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onMoveUp) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up")
            }
            IconButton(onClick = onMoveDown) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down")
            }
            Switch(checked = dictionary.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete dictionary")
            }
        }
    }
}

@Composable
private fun CatalogDictionaryRow(
    dictionary: CatalogDictionary,
    installed: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(dictionary.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "~${dictionary.sizeMb} MB · ${dictionary.license}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onDownload,
                enabled = !installed && !downloading,
            ) {
                Text(
                    when {
                        installed -> "Installed"
                        downloading -> "Working…"
                        else -> "Download"
                    },
                )
            }
        }
    }
}
