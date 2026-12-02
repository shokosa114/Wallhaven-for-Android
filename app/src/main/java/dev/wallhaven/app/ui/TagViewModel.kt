package dev.wallhaven.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.wallhaven.app.WallhavenApp
import dev.wallhaven.app.data.Category
import dev.wallhaven.app.data.Filters
import dev.wallhaven.app.data.PersistedFilters
import dev.wallhaven.app.data.Prefs
import dev.wallhaven.app.data.Purity
import dev.wallhaven.app.data.Repo
import dev.wallhaven.app.data.SortKey
import dev.wallhaven.app.data.TopRange
import dev.wallhaven.app.data.Wallpaper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import dev.wallhaven.app.data.Thumbs

data class TagState(
    val tags: List<dev.wallhaven.app.data.Tag> = emptyList(),
    val categories: List<dev.wallhaven.app.data.TagCategory> = emptyList(),
    val type: String = "popular",
    val loading: Boolean = false,
    val error: String? = null,
    val query: String = "",
)

class TagViewModel : ViewModel() {
    private val _state = MutableStateFlow(TagState())
    val state: StateFlow<TagState> = _state.asStateFlow()

    fun load(type: String) {
        _state.update { it.copy(type = type, loading = true, error = null, query = "") }
        viewModelScope.launch {
            runCatching { Repo.tagList(type, 1) }
                .onSuccess { r ->
                    _state.update {
                        it.copy(tags = r.tags, categories = r.categories, loading = false)
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = e.message) }
                }
        }
    }

    fun search(q: String) {
        if (q.isBlank()) {
            load(_state.value.type)
            return
        }
        _state.update { it.copy(loading = true, query = q, error = null) }
        viewModelScope.launch {
            runCatching { Repo.tagSearch(q) }
                .onSuccess { list -> _state.update { it.copy(tags = list, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }
}

/* ===================================================================
   设置
   =================================================================== */
