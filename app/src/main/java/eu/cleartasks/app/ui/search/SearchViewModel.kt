package eu.cleartasks.app.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.SearchHits
import eu.cleartasks.app.core.Searchable
import eu.cleartasks.app.data.TaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

private const val QUERY = "query"

/** What was found for [query]. */
data class SearchState(val query: String = "", val hits: SearchHits? = null)

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(repository: TaskRepository, private val saved: SavedStateHandle) : ViewModel() {
    private val queries = saved.getStateFlow(QUERY, "")

    val query: String get() = queries.value

    /** Runs behind [query] while it is being typed. Without a word to look for there are no hits. */
    val state: StateFlow<SearchState> = combine(queries, repository.allTasks.map(::Searchable), ::Pair)
        .mapLatest { (query, tasks) ->
            if (query.isBlank()) SearchState() else SearchState(query, tasks.search(query))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchState())

    fun type(text: String) {
        saved[QUERY] = text
    }
}
