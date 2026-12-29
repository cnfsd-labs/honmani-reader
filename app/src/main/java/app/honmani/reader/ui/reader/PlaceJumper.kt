package app.honmani.reader.ui.reader

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import app.honmani.reader.data.library.Around
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.WayBack
import app.honmani.reader.data.sync.ProgressSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Jumps in the open book (the slider, a bookmark, a search hit) the way the in-book search
 * always opened a hit: ttu's character count becomes its saved position and the page reloads
 * ([TtuLibrary.openHit]). Each jump offers "Back to where you were" in [snackbar], the reader menu keeps offering it ([wayBack]), and tells
 * [sync] that ttu's first save after the reload is a look, not reading (see [ProgressSync.onJump]).
 */
class PlaceJumper(
    private val ttu: TtuLibrary,
    private val sync: ProgressSync,
    private val scope: CoroutineScope,
    private val snackbar: SnackbarHostState,
    private val wayBack: WayBack,
) {
    /**
     * Opens the book at [characters] of [total]; the text next to that place ([before] it and the
     * [match] after it, may be blank) is how the page finds the spot to show. [text], if known,
     * names the place the reader jumps from.
     */
    fun jump(
        ttuId: Long,
        characters: Long,
        total: Long,
        before: String,
        match: String,
        text: BookText?,
        message: String,
        backLabel: String,
    ) {
        scope.launch {
            val from = try {
                ttu.bookmark(ttuId).first
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: 0L
            val fromSpot = text?.aroundPageStart(from.toInt())
            try {
                sync.onJump(ttuId, characters)
                ttu.openHit(ttuId, characters, fraction(characters, total), before, match)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            wayBack.jumped(ttuId, from, characters, total)
            offerBack(ttuId, from, total, fromSpot, message, backLabel)
        }
    }

    /**
     * Shows [message] with [backLabel], which opens the book at [from] of [total] again ([fromSpot]:
     * the text there, if known). Also used after progress sync moved the book when it opened.
     */
    fun offerBack(ttuId: Long, from: Long, total: Long, fromSpot: Around?, message: String, backLabel: String) {
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            val result = snackbar.showSnackbar(message, backLabel, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) goBack(ttuId, from, total, fromSpot)
        }
    }

    /** Opens the book at [place], where the reader was before the last jump; [text], if known, finds the spot. */
    fun back(place: WayBack.Place, text: BookText?) {
        snackbar.currentSnackbarData?.dismiss()
        scope.launch { goBack(place.ttuId, place.characters, place.total, text?.aroundPageStart(place.characters.toInt())) }
    }

    private suspend fun goBack(ttuId: Long, from: Long, total: Long, fromSpot: Around?) {
        try {
            // Reloading at the earlier spot fires an immediate bookmark save from ttu: treat it
            // as a jump so glancing back does not overwrite a further position on the sync server.
            sync.onJump(ttuId, from)
            ttu.openHit(ttuId, from, fraction(from, total), fromSpot?.hint.orEmpty(), fromSpot?.match.orEmpty())
            wayBack.clear()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The reader is gone (the book was closed meanwhile).
        }
    }

    private fun fraction(characters: Long, total: Long) = if (total <= 0) 0.0 else (characters.toDouble() / total).coerceIn(0.0, 1.0)
}
