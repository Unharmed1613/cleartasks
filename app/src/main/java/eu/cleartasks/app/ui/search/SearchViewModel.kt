package eu.cleartasks.app.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.SearchHits
import eu.cleartasks.app.core.Searchable
import eu.cleartasks.app.core.TagCount
import eu.cleartasks.app.core.tagKey
import eu.cleartasks.app.core.tagsByUse
import eu.cleartasks.app.data.TaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val QUERY = "query"
private const val TAGS = "tags"

/**
 * What was found for [query] and the tags [chosen]. [offered] are the tags to narrow it by: all of
 * them at first, then those that a task found has.
 */
data class SearchState(
    val query: String = "",
    val chosen: List<String> = emptyList(),
    val hits: SearchHits? = null,
    val offered: List<TagCount> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(private val repository: TaskRepository, private val saved: SavedStateHandle) : ViewModel() {
    private val queries = saved.getStateFlow(QUERY, "")

    val query: String get() = queries.value

    // An ArrayList, which a Bundle can hold.
    private val savedTags = saved.getStateFlow(TAGS, ArrayList<String>())

    /** The tags that all have to be there. */
    val chosen: StateFlow<List<String>> = savedTags

    /** All tags there are. */
    val tags: Flow<List<TagCount>> = repository.tags

    /** Runs behind [query] while it is being typed. Without a word or tag to look for there are no hits. */
    val state: StateFlow<SearchState> =
        combine(queries, savedTags, repository.allTasks.map { it to Searchable(it) }, ::Triple)
        .mapLatest { (query, chosen, all) ->
            val (tasks, searchable) = all
            if (query.isBlank() && chosen.isEmpty()) return@mapLatest SearchState(offered = tagsByUse(tasks))
            val keys = chosen.map(::tagKey).toSet()
            val hits = searchable.search(query, keys)
            val offered = if (query.isNotBlank()) emptyList()
                else tagsByUse(hits.open + hits.done).filter { tagKey(it.name) !in keys }
            SearchState(query, chosen, hits, offered)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchState())

    fun type(text: String) {
        saved[QUERY] = text
    }

    fun toggleTag(name: String) = choose { tags ->
        val left = tags.filter { tagKey(it) != tagKey(name) }
        if (left.size < tags.size) left else tags + name
    }

    /** Looks for nothing but this tag. */
    fun showTag(name: String) {
        type("")
        choose { listOf(name) }
    }

    fun clear() {
        type("")
        choose { emptyList() }
    }

    fun renameTag(from: String, to: String) {
        viewModelScope.launch {
            repository.renameTag(from, to)
            choose { tags -> tags.map { if (tagKey(it) == tagKey(from)) to else it }.distinctBy(::tagKey) }
        }
    }

    fun deleteTag(name: String) {
        viewModelScope.launch {
            repository.deleteTag(name)
            choose { tags -> tags.filter { tagKey(it) != tagKey(name) } }
        }
    }

    private fun choose(change: (List<String>) -> List<String>) {
        saved[TAGS] = ArrayList(change(chosen.value))
    }
}
