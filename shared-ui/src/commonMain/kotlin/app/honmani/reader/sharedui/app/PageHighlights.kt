package app.honmani.reader.sharedui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.honmani.reader.data.library.HighlightDao
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.data.settings.HighlightSettings
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.highlight_removed
import app.honmani.reader.sharedui.resources.highlight_saved
import app.honmani.reader.ui.reader.HighlightControls
import app.honmani.reader.ui.reader.SelectedPassage
import app.honmani.reader.ui.reader.TapLookup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/** The highlights of the book on the page: its file's hash, its length as highlights count, and what is saved. */
data class PageHighlights(val contentHash: String, val total: Long, val saved: List<HighlightEntity>)

/**
 * Making, recolouring and removing highlights from the lookup beside a book (the desktop window).
 * The lookup stays open, so what was done and its undo show there: a message at the window's
 * foot would lie behind the page.
 */
class HighlightEditor(
    private val dao: HighlightDao,
    private val settings: HighlightSettings,
    private val scope: CoroutineScope,
    private val onChanged: () -> Unit = {},
) {
    /** What was done last, and how to take it back. */
    class Done(val message: StringResource, val undo: () -> Unit)

    var page by mutableStateOf<PageHighlights?>(null)
    var done by mutableStateOf<Done?>(null)
        private set

    /** What this lookup's own highlight covers, once it is made: the lookup is then one of a highlighted text. */
    private var made by mutableStateOf<SelectedPassage?>(null)

    /** Counts the lookups: what was saved for an earlier one no longer speaks up in the next. */
    @Volatile
    private var lookup = 0

    /** Another word was looked up, or none is any more. */
    fun onLookup() {
        lookup++
        done = null
        made = null
    }

    /** The colours to offer for [tap]; null: nothing to highlight there. */
    fun controls(tap: TapLookup?): HighlightControls? {
        val page = page ?: return null
        if (tap == null) return null
        val existing = tap.highlightId?.let { id -> page.saved.firstOrNull { it.id == id } }
            ?: made?.let { place -> page.saved.firstOrNull { it.start == place.start && it.end == place.end } }
        if (existing != null) return change(existing)
        val extents = tap.selected?.takeIf { tap.bySelection } ?: return null
        return HighlightControls(
            current = null,
            extents = extents.available.mapValues { it.value.text },
            rememberedExtent = settings.extent.value,
            onExtentChosen = { settings.setExtent(it.name) },
            onPick = { color, extent -> save(page, extents[extent], color) },
            onRemove = null,
            onNote = { note, extent -> save(page, extents[extent], color = null, note) },
        )
    }

    private fun change(existing: HighlightEntity) = HighlightControls(
        current = existing.color,
        existing = existing,
        onPick = { color, _ ->
            scope.launch {
                dao.setColor(existing.id, color)
                onChanged()
            }
        },
        onRemove = {
            val of = lookup
            scope.launch {
                dao.delete(existing.id)
                if (of == lookup) done = Done(Res.string.highlight_removed) { takeBack { dao.put(existing) } }
            }
        },
        onNote = { note, _ -> scope.launch { dao.setNote(existing.id, note) } },
    )

    private fun save(page: PageHighlights, passage: SelectedPassage, color: Int?, note: String = "") {
        val of = lookup
        scope.launch {
            made = passage
            val same = page.saved.firstOrNull { it.start == passage.start && it.end == passage.end }
            if (same != null) {
                if (color != null) dao.setColor(same.id, color)
                if (note.isNotBlank()) dao.setNote(same.id, note)
            } else {
                val saved = dao.saveReplacingOverlaps(
                    HighlightEntity(
                        contentHash = page.contentHash, start = passage.start, end = passage.end, color = color ?: 0,
                        text = passage.text, total = page.total, createdAt = System.currentTimeMillis(), note = note,
                    ),
                )
                if (of == lookup) done = Done(Res.string.highlight_saved) { takeBack { dao.undoSave(saved) } }
            }
            onChanged()
        }
    }

    private fun takeBack(action: suspend () -> Unit) {
        done = null
        scope.launch { action() }
    }
}
