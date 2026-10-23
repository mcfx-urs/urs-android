package ch.mcfx.urs.data

import ch.mcfx.urs.data.remote.TagDto
import ch.mcfx.urs.data.remote.TagUpdatePayload
import ch.mcfx.urs.data.remote.UrsApi
import ch.mcfx.urs.data.sync.PullCursorStore
import ch.mcfx.urs.data.sync.PullOutcome
import ch.mcfx.urs.data.sync.pullCatching
import ch.mcfx.urs.data.sync.pullDelta
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The per-feature tag pools (mcfx-urs/urs-backend#26); [wire] is the backend's `domain` value. */
enum class TagDomain(val wire: String) {
    NOTE("note"),
    KANBAN("kanban"),
    ASSET("asset"),
    STORE("store"),
}

/**
 * Cache of the caller's tags of all feature pools (mcfx-urs/urs-backend#26) —
 * [suggest] answers tag-input autocomplete of one feature from this
 * in-memory snapshot
 * instead of a network call per keystroke, replacing the old per-feature
 * local-DB-derived suggestion queries (which only ever knew about tags on
 * already-fetched notes/cards). [refreshFromBackend] is wired into
 * [ch.mcfx.urs.data.sync.PullCoordinator] like every other domain. A tag
 * created moments ago (before the next pull) simply won't suggest yet —
 * the same eventually-consistent tradeoff already accepted elsewhere in
 * this offline-first app. [tags] additionally exposes the full pool
 * reactively for the Settings → Tags screen (mcfx-urs/urs-android#103).
 */
class TagRepository(private val api: UrsApi, private val cursorStore: PullCursorStore) {

    private val _tags = MutableStateFlow<List<TagDto>>(emptyList())
    val tags: StateFlow<List<TagDto>> = _tags.asStateFlow()

    fun suggest(domain: TagDomain, query: String): List<String> =
        FuzzyMatch.rank(_tags.value.filter { it.domain == domain.wire }.map { it.name }, query, limit = 10)

    /** The pool lives in memory only, so a cursor is trusted only while the pool is loaded. */
    suspend fun refreshFromBackend(): PullOutcome = pullCatching("TagRepository") {
        cursorStore.pullDelta(
            domain = CURSOR_KEY,
            hasLocalData = { _tags.value.isNotEmpty() },
            fetch = { since -> api.getTagsDelta(since) },
            applyFull = { items -> _tags.value = items },
            applyDelta = { items, deletedIds ->
                _tags.update { current ->
                    val changedIds = items.mapNotNull { it.tagId }.toSet()
                    current.filter { it.tagId == null || (it.tagId !in changedIds && it.tagId !in deletedIds) } + items
                }
            },
        )
    }

    /**
     * Recolor and/or rename an existing tag of a pool — a direct,
     * synchronous REST call, same shape as [CatalogRepository]'s manual
     * create/update calls, updating the in-memory pool from the request's
     * own input rather than re-fetching. A null argument stays unchanged.
     */
    suspend fun updateTag(domain: TagDomain, name: String, newName: String? = null, color: String? = null) {
        api.updateTag(name, domain.wire, TagUpdatePayload(name = newName, color = color))
        _tags.update { list ->
            list.map {
                if (it.domain == domain.wire && it.name == name) {
                    it.copy(name = newName ?: it.name, color = color ?: it.color)
                } else {
                    it
                }
            }
        }
    }

    /** Delete a tag of a pool; the backend removes it from everything it was attached to. */
    suspend fun deleteTag(domain: TagDomain, name: String) {
        api.deleteTag(name, domain.wire)
        _tags.update { list -> list.filterNot { it.domain == domain.wire && it.name == name } }
    }
}

private const val CURSOR_KEY = "Tag"
