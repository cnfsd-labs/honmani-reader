package app.honmani.reader.data.dictionary

import kotlinx.coroutines.flow.Flow

class DictionaryRepository(
    private val dao: DictionaryDao,
    private val metaDao: TermMetaDao? = null,
    private val deleteById: suspend (Long) -> Unit = { dao.delete(it) },
) {
    /** Installed dictionaries; imports in progress are not included. */
    val dictionaries: Flow<List<DictionaryEntity>> = dao.observeReady()

    /** What a dictionary without words of its own says about words. */
    suspend fun kinds(id: Long): Set<TermMetaEntity.Kind> = metaDao?.kinds(id).orEmpty().toSet()

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    suspend fun delete(id: Long) = deleteById(id)

    /**
     * Moves dictionary [id] one place up ([by] -1) or down (+1) in the order lookups show
     * dictionaries in; all places are written again as 0, 1, 2, …
     */
    /** One place up or down ([by] -1 or 1) among those of its kind, or [toTop] before all of them. */
    suspend fun move(id: Long, by: Int, toTop: Boolean = false) {
        val ordered = dao.allReady().sortedWith(compareBy({ it.priority }, { it.title })).toMutableList()
        val from = ordered.indexOfFirst { it.id == id }
        if (from < 0) return
        // Past the next one of its kind: the screen lists those with meanings and the others apart.
        val to = generateSequence(from + by) { it + by }.takeWhile { it in ordered.indices }
            .filter { ordered[it].hasMeanings == ordered[from].hasMeanings }
            .let { if (toTop) it.lastOrNull() else it.firstOrNull() } ?: return
        ordered.add(to, ordered.removeAt(from))
        ordered.forEachIndexed { place, dictionary ->
            if (dictionary.priority != place) dao.setPriority(dictionary.id, place)
        }
    }
}
