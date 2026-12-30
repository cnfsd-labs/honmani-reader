/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.honmani.reader.anki.AnkiDroid
import app.honmani.reader.data.backup.ContentFolderTarget
import app.honmani.reader.data.library.DEVICE_STORAGE_URI
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.ResolverDocumentTree
import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.data.manga.MangaRotation
import app.honmani.reader.review.ReviewReminderWorker
import app.honmani.reader.sharedui.platform.PickedPlatformFile
import app.honmani.reader.sharedui.platform.PickedPlatformFolder
import app.honmani.reader.sharedui.platform.PlatformActions
import app.honmani.reader.sharedui.platform.pickedFile
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.about_no_browser
import app.honmani.reader.sharedui.resources.email_no_app
import app.honmani.reader.ui.anki.AnkiProblemNotice
import app.honmani.reader.ui.lookup.LookupActivity
import app.honmani.reader.widget.HonmaniWidget
import app.honmani.reader.widget.WidgetRefreshWorker
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Android implementation of `:shared-ui`'s [PlatformActions], bound to [ComponentActivity]
 * activity-result launchers for SAF document/folder pickers and Android 13 notification permission.
 */
class AndroidPlatformActions(
    private val activity: ComponentActivity,
) : PlatformActions {
    private val appContext = activity.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    override val isDesktop: Boolean = false
    override val supportsAnkiDroid: Boolean = true
    override val supportsAnkiConnect: Boolean = false
    override val supportsMobileDataSetting: Boolean = true
    override val supportsWidget: Boolean = true

    private var pendingFileContinuation: CancellableContinuation<PickedPlatformFile?>? = null
    private var pendingFolderContinuation: CancellableContinuation<PickedPlatformFolder?>? = null
    private var pendingNotificationCallback: ((Boolean) -> Unit)? = null

    private val openDocumentLauncher: ActivityResultLauncher<Array<String>> =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val cont = pendingFileContinuation
            pendingFileContinuation = null
            if (cont == null || !cont.isActive) return@registerForActivityResult
            if (uri == null) {
                cont.resume(null)
                return@registerForActivityResult
            }
            cont.resume(pickedFile(appContext, uri))
        }

    private val openDocumentTreeLauncher: ActivityResultLauncher<Uri?> =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val cont = pendingFolderContinuation
            pendingFolderContinuation = null
            if (cont == null || !cont.isActive) return@registerForActivityResult
            if (uri == null) {
                cont.resume(null)
                return@registerForActivityResult
            }
            persistTreePermission(uri)
            val handle = uri.toString()
            cont.resume(
                PickedPlatformFolder(
                    handle = handle,
                    displayName = ContentFolderTarget(appContext.contentResolver).displayName(handle)?.takeIf { it.isNotBlank() }
                        ?: WatchedFolder.nameOf(handle),
                ),
            )
        }

    private var pendingSaveContinuation: CancellableContinuation<Uri?>? = null

    private class NewDocument(val name: String, val mimeType: String)

    /** Like `ActivityResultContracts.CreateDocument`, for any file type. */
    private class CreateAnyDocument : ActivityResultContract<NewDocument, Uri?>() {
        override fun createIntent(context: Context, input: NewDocument): Intent =
            Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(input.mimeType)
                .putExtra(Intent.EXTRA_TITLE, input.name)

        override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
            intent.takeIf { resultCode == Activity.RESULT_OK }?.data
    }

    private val createDocumentLauncher: ActivityResultLauncher<NewDocument> =
        activity.registerForActivityResult(CreateAnyDocument()) { uri ->
            val cont = pendingSaveContinuation
            pendingSaveContinuation = null
            if (cont?.isActive == true) cont.resume(uri)
        }

    private val requestPermissionLauncher: ActivityResultLauncher<String> =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val callback = pendingNotificationCallback
            pendingNotificationCallback = null
            callback?.invoke(granted)
        }

    override suspend fun pickBookFile(extensions: List<String>): PickedPlatformFile? =
        suspendCancellableCoroutine { cont ->
            pendingFileContinuation?.cancel()
            pendingFileContinuation = cont
            cont.invokeOnCancellation {
                if (pendingFileContinuation === cont) pendingFileContinuation = null
            }
            runOnMain {
                try {
                    openDocumentLauncher.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    if (pendingFileContinuation === cont) pendingFileContinuation = null
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    override suspend fun pickFolder(title: String): PickedPlatformFolder? =
        suspendCancellableCoroutine { cont ->
            pendingFolderContinuation?.cancel()
            pendingFolderContinuation = cont
            cont.invokeOnCancellation {
                if (pendingFolderContinuation === cont) pendingFolderContinuation = null
            }
            runOnMain {
                try {
                    openDocumentTreeLauncher.launch(DEVICE_STORAGE_URI)
                } catch (_: ActivityNotFoundException) {
                    if (pendingFolderContinuation === cont) pendingFolderContinuation = null
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    override fun openDocumentTree(handle: String): DocumentTree? {
        if (handle.isBlank()) return null
        return try {
            ResolverDocumentTree(appContext.contentResolver, Uri.parse(handle))
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override fun openExternalUrl(url: String) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            appContext.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            (appContext as HonmaniApplication).container.showMessage(textOf(Res.string.about_no_browser, url))
        }
    }

    override fun composeEmail(address: String, subject: String, body: String) {
        // The whole message in the address: some mail apps ignore the extras of a SENDTO.
        val uri = Uri.parse("mailto:$address?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
        try {
            appContext.startActivity(Intent(Intent.ACTION_SENDTO, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            (appContext as HonmaniApplication).container.showMessage(textOf(Res.string.email_no_app, address))
        }
    }

    override val confirmsCopies: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override fun copyToClipboard(text: String) {
        val clipboard = appContext.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Honmani", text))
    }

    override suspend fun shareOrSaveFile(file: File, mimeType: String, suggestedName: String): Boolean {
        if (!file.isFile) return false
        val shareDir = File(appContext.cacheDir, "share").apply { mkdirs() }
        val safeName = suggestedName.replace(Regex("[^A-Za-z0-9._\\- ]"), "_")
            .trim()
            .ifEmpty { file.name }
        val staged = File(shareDir, safeName)
        return runCatching {
            if (file.canonicalFile != staged.canonicalFile) {
                file.copyTo(staged, overwrite = true)
            }
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}${AnkiDroid.FILE_PROVIDER_SUFFIX}",
                staged,
            )
            val send = Intent(Intent.ACTION_SEND)
                .setType(mimeType)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TITLE, suggestedName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // ClipData lets the share sheet show a picture as its preview.
            send.clipData = ClipData.newRawUri(null, uri)
            val chooser = Intent.createChooser(send, suggestedName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(chooser)
        }.isSuccess
    }

    override suspend fun saveFile(suggestedName: String, mimeType: String, write: suspend (OutputStream) -> Unit): Boolean {
        val uri = suspendCancellableCoroutine<Uri?> { cont ->
            pendingSaveContinuation?.cancel()
            pendingSaveContinuation = cont
            cont.invokeOnCancellation {
                if (pendingSaveContinuation === cont) pendingSaveContinuation = null
            }
            runOnMain {
                try {
                    createDocumentLauncher.launch(NewDocument(suggestedName, mimeType))
                } catch (_: ActivityNotFoundException) {
                    if (pendingSaveContinuation === cont) pendingSaveContinuation = null
                    if (cont.isActive) cont.resume(null)
                }
            }
        } ?: return false
        withContext(Dispatchers.IO) {
            val out = appContext.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot write $uri")
            out.use { write(it) }
        }
        return true
    }

    override fun isMihonInstalled(): Boolean = findInstalledMihonPackage() != null

    override fun openMihonApp(): Boolean {
        val pkg = findInstalledMihonPackage() ?: return false
        val launch = appContext.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            appContext.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    override fun searchInMihon(query: String): Boolean {
        val pkg = findInstalledMihonPackage() ?: return false
        return runCatching {
            appContext.startActivity(mihonSearchIntent(pkg, query))
            true
        }.getOrDefault(false) || openMihonApp()
    }

    override fun sendProgressToMihon(backup: File, ownBackupName: String): Boolean {
        // Backups are called app.mihon_2026-12-30_12-00.tachibk, by the app that wrote them.
        val writer = ownBackupName.substringBefore('_').takeIf { name -> name in MIHON_PACKAGES && appContext.packageManager.getLaunchIntentForPackage(name) != null }
        val pkg = writer ?: findInstalledMihonPackage() ?: return false
        return runCatching {
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}${AnkiDroid.FILE_PROVIDER_SUFFIX}", backup)
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/octet-stream")
                    .setPackage(pkg)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }

    override fun keepScreenOn(on: Boolean) {
        runOnMain {
            if (on) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    override fun showSystemBars(show: Boolean) = runOnMain {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (show) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun setRotation(rotation: MangaRotation) = runOnMain {
        activity.requestedOrientation = when (rotation) {
            MangaRotation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            MangaRotation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            MangaRotation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    override fun setVolumePageTurn(onTurn: ((next: Boolean) -> Unit)?) {
        (activity as? HonmaniActivity)?.volumePageTurn = onTurn
    }

    override val ankiProblem = mutableStateOf<AnkiProblemNotice?>(null)

    override val isRecreating: Boolean get() = activity.isChangingConfigurations

    override fun openInDictionary(text: String, preview: Boolean) {
        activity.startActivity(
            Intent(activity, LookupActivity::class.java)
                .setAction(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text)
                .putExtra(LookupActivity.EXTRA_PREVIEW, preview),
        )
    }

    override fun refreshWidget() = HonmaniWidget.refresh(appContext)

    override fun widgetRefreshChanged() = WidgetRefreshWorker.sync(appContext)

    override val hasReviewReminder get() = true

    override fun reviewReminderChanged() = ReviewReminderWorker.schedule(appContext)

    override fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            onResult(true)
            return
        }
        runOnMain {
            pendingNotificationCallback = onResult
            try {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (_: Exception) {
                pendingNotificationCallback = null
                onResult(false)
            }
        }
    }

    private fun findInstalledMihonPackage(): String? {
        val pm = appContext.packageManager
        return MIHON_PACKAGES.firstOrNull { pkg -> pm.getLaunchIntentForPackage(pkg) != null }
    }

    private fun persistTreePermission(uri: Uri) {
        val resolver = appContext.contentResolver
        try {
            resolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // Provider refused persistable grant; current session grant still works.
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        val MIHON_PACKAGES: List<String> = listOf(
            "app.mihon",
            "app.mihon.foss",
            "app.mihon.dev",
            "eu.kanade.tachiyomi",
            "eu.kanade.tachiyomi.sy",
            "eu.kanade.tachiyomi.j2k",
            "eu.kanade.tachiyomi.az",
            "app.chimahon",
        )
    }
}

/** The search Mihon and the Tachiyomi forks offer other apps. */
internal fun mihonSearchIntent(packageName: String, query: String): Intent = Intent("eu.kanade.tachiyomi.SEARCH")
    .setPackage(packageName)
    .putExtra("query", query.trim())
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
