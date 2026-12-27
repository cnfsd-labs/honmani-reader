@file:OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)

package app.honmani.reader.desktop.look

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SAVED_STATE_REGISTRY_OWNER_KEY
import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.enableSavedStateHandles
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import app.honmani.reader.desktop.DesktopContainer
import app.honmani.reader.desktop.DesktopPlatformActions
import app.honmani.reader.sharedui.app.SharedHonmaniApp
import app.honmani.reader.sharedui.manga.MangaSeriesScreen
import app.honmani.reader.sharedui.platform.BackHandlers
import app.honmani.reader.sharedui.platform.PlatformActions
import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat

/**
 * Pictures of the app's screens at a phone's size, without a phone: opens the data in a folder (a
 * copy: it is written to) and follows a script, one step per line (`scripts/look/README.md`).
 * A tool, not a test.
 */
fun main(args: Array<String>) {
    val data = File(args[0])
    val out = File(args[1]).apply { mkdirs() }
    val options = args.drop(2).takeWhile { it.startsWith("--") }.map { it.removePrefix("--") }.toSet()
    val steps = args.drop(2 + options.size).flatMap { File(it).readLines() }.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    val container = DesktopContainer(data)
    container.difficultyStore.load()
    val status = runBlocking {
        withContext(Dispatchers.Main) {
            runCatching { Look(container, out, dark = "light" !in options, wide = "wide" in options, large = "large" in options).run(steps) }
        }
    }
    status.exceptionOrNull()?.printStackTrace()
    exitProcess(if (status.isSuccess) 0 else 1)
}

private class Look(private val container: DesktopContainer, private val out: File, dark: Boolean, wide: Boolean, large: Boolean) {
    private val density = if (wide) 1.5f else 2.625f
    private val width = if (wide) 1800 else 1080
    private val height = if (wide) 1200 else 2220
    private var time = 0L

    /** The screens' lifecycle (always in front) and view models. */
    private val owner = object : SavedStateRegistryOwner, ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle = LifecycleRegistry(this)
        override val viewModelStore = ViewModelStore()
        override val savedStateRegistry get() = saved.savedStateRegistry
        override val defaultViewModelProviderFactory = viewModelFactory { }
        override val defaultViewModelCreationExtras = MutableCreationExtras().also {
            it[SAVED_STATE_REGISTRY_OWNER_KEY] = this
            it[VIEW_MODEL_STORE_OWNER_KEY] = this
        }

        init {
            saved.performAttach()
            enableSavedStateHandles()
            saved.performRestore(null)
            lifecycle.currentState = Lifecycle.State.RESUMED
        }
    }

    private val desktop = DesktopPlatformActions({ null }, container.applicationScope, { println("message: $it") })

    // A phone's layout and wording, as far as the shared screens decide them.
    private val actions: PlatformActions = if (wide) desktop else object : PlatformActions by desktop {
        override val isDesktop = false
        override val supportsAnkiDroid = true
        override val supportsAnkiConnect = false
        override val supportsWidget = true
    }

    private val scene = ImageComposeScene(width, height, Density(density, if (large) 2f else 1f), coroutineContext = Dispatchers.Main) {
        CompositionLocalProvider(
            LocalLifecycleOwner provides owner,
            LocalViewModelStoreOwner provides owner,
            LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light,
        ) {
            SharedHonmaniApp(
                container = container,
                actions = actions,
                readerSlot = { _, _, _, _, _, _ -> },
                mangaSeriesSlot = { series, back, open -> MangaSeriesScreen(series, back, open) },
                mangaViewerSlot = { _, _, _, _, _, _ -> },
            )
        }
    }

    suspend fun run(steps: List<String>) {
        // Time for the library to load, unless the script watches the start itself.
        if (steps.firstOrNull() != "now") pass(2_500)
        for (step in steps) {
            val (command, rest) = step.split(" ", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            when (command) {
                "now" -> Unit
                "wait" -> pass(rest.toLong())
                "tap" -> tap(find(rest).center)
                "tapxy" -> rest.split(",").let { (x, y) -> tap(Offset(x.toFloat(), y.toFloat())) }
                "hold" -> hold(find(rest).center)
                "scroll" -> drag(rest.toFloat())
                "swipe" -> rest.split(",").map { it.toFloat() }.let { (x1, y1, x2, y2) -> drag(Offset(x1, y1), Offset(x2, y2)) }
                // A dialog of its own closes with Escape, the screens with the back gesture.
                "back" -> if (scene.semanticsOwners.size > 1) {
                    scene.sendKeyEvent(KeyEvent(Key.Escape, KeyEventType.KeyDown))
                    scene.sendKeyEvent(KeyEvent(Key.Escape, KeyEventType.KeyUp))
                } else {
                    BackHandlers.back()
                }
                "shot" -> shot(rest)
                // frames <name> <count> <milliseconds between>
                "frames" -> rest.split(" ").let { (name, count, every) ->
                    repeat(count.toInt()) { shot("%s-%02d".format(name, it)); pass(every.toLong(), realTime = false) }
                }
                "texts" -> nodes().forEach { println("${it.label()} ${it.boundsInWindow}") }
                else -> error("Unknown step: $step")
            }
            if (command in setOf("tap", "tapxy", "hold", "back", "swipe", "scroll")) pass(700)
        }
    }

    private fun frame() = scene.render(time)

    /** Draws the frames of [ms] of the app's clock, and by default waits as long for work in the background. */
    private suspend fun pass(ms: Long, realTime: Boolean = true) {
        val until = time + ms * 1_000_000
        val started = System.nanoTime()
        while (time < until || (realTime && System.nanoTime() - started < ms * 1_000_000)) {
            time += FRAME
            // An unchanged picture need not be drawn again.
            if (scene.hasInvalidations()) frame()
            delay(if (realTime) 6 else 1)
        }
    }

    private fun shot(name: String) {
        val png = frame().encodeToData(EncodedImageFormat.PNG)!!.bytes
        File(out, "$name.png").writeBytes(png)
        println("shot $name")
    }

    private suspend fun tap(at: Offset) {
        pointer(PointerEventType.Press, at)
        pass(60)
        pointer(PointerEventType.Release, at)
    }

    private suspend fun hold(at: Offset) {
        pointer(PointerEventType.Press, at)
        pass(700)
        pointer(PointerEventType.Release, at)
    }

    /** Moves the content up by [dp] (down if negative), without a fling. */
    private suspend fun drag(dp: Float) {
        val middle = Offset(width / 2f, height / 2f)
        var left = dp * density
        while (kotlin.math.abs(left) > 1f) {
            val part = left.coerceIn(-height * 0.6f, height * 0.6f)
            drag(middle + Offset(0f, part / 2), middle - Offset(0f, part / 2))
            left -= part
        }
    }

    private suspend fun drag(from: Offset, to: Offset) {
        pointer(PointerEventType.Press, from)
        repeat(12) {
            pointer(PointerEventType.Move, from + (to - from) * ((it + 1) / 12f))
            pass(16)
        }
        repeat(4) { pointer(PointerEventType.Move, to); pass(40) }
        pointer(PointerEventType.Release, to)
    }

    private fun pointer(type: PointerEventType, at: Offset) =
        scene.sendPointerEvent(type, at, timeMillis = time / 1_000_000, type = PointerType.Touch)

    private fun nodes(): List<SemanticsNode> = scene.semanticsOwners.flatMap { owner ->
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        all(owner.unmergedRootSemanticsNode)
    }.filter { it.label().isNotEmpty() }

    private fun SemanticsNode.label(): String =
        (config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + config.getOrNull(SemanticsProperties.ContentDescription).orEmpty())
            .joinToString(" ")

    /** The node saying [text], exactly if there is one, else containing it; "text#2" for the second. */
    private fun find(text: String): Rect {
        val wanted = text.substringBeforeLast('#')
        val index = text.substringAfterLast('#', "1").toIntOrNull() ?: 1
        val shown = nodes().filter { it.boundsInWindow.let { b -> b.width > 0 && b.height > 0 && b.center.y in 0f..height.toFloat() && b.center.x in 0f..width.toFloat() } }
        val found = shown.filter { it.label() == wanted }.ifEmpty { shown.filter { wanted in it.label() } }
        return found.getOrNull(index - 1)?.boundsInWindow ?: error("Nothing says \"$text\". On screen: ${shown.map { it.label() }}")
    }

    private companion object {
        const val FRAME = 16_000_000L
    }
}
