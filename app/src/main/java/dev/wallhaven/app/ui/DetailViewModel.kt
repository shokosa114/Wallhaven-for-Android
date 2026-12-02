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

data class DetailState(
    val wallpaper: Wallpaper? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

class DetailViewModel(private val prefs: Prefs) : ViewModel() {

    private val _state = MutableStateFlow(DetailState())
    val state: StateFlow<DetailState> = _state.asStateFlow()

    private val _isFav = MutableStateFlow(false)
    val isFav: StateFlow<Boolean> = _isFav.asStateFlow()

    fun load(w: Wallpaper) {
        _state.value = DetailState(wallpaper = w, loading = true)
        viewModelScope.launch {
            _isFav.value = prefs.isFavorite(w.id)
            try {
                val full = Repo.detail(w.id)
                _state.value = DetailState(wallpaper = full, loading = false)
                // 只在拿到完整数据后写历史。
                // 早期先用列表项 w 写一次、成功后再写一次，
                // 但列表项的 thumbs/path 可能不完整（部分响应缺字段），
                // 首次写入就留下坏 thumb，表现为"历史缩略图不显示，
                // 点进大图再退出才正常"。
                prefs.pushHistory(full)
            } catch (e: Exception) {
                _state.value = DetailState(wallpaper = w, loading = false, error = e.message)
                // 详情拉取失败时才退回用列表项写历史，至少保证记录不丢
                if (w.path.isNotBlank() && !w.path.contains("/orig/")) {
                    prefs.pushHistory(w)
                }
            }
        }
    }

    /**
     * 按 id 打开详情（口令分享用）。
     *
     * 立即返回占位对象让 UI 跳转；完整数据由 [load] 在后台拉取后替换。
     * 占位对象的图片用 /orig/ 缩略图地址：它一定存在，
     * 而推测的全尺寸路径可能因扩展名（png/jpg）猜错而 404。
     */
    fun openById(id: String): Wallpaper {
        val dir = id.take(2)
        val placeholder = Wallpaper(
            id = id,
            // 先给 /orig/ 兜底，详情返回后会被真实 path 替换
            path = "https://th.wallhaven.cc/orig/$dir/$id.jpg",
            resolution = "",
        )
        load(placeholder)
        return placeholder
    }


    fun toggleFav() {
        val w = _state.value.wallpaper ?: return
        viewModelScope.launch {
            _isFav.value = prefs.toggleFavorite(w)
        }
    }

    fun similar(onResult: (List<Wallpaper>) -> Unit) {
        val w = _state.value.wallpaper ?: return
        viewModelScope.launch {
            runCatching { Repo.similar(w.id) }
                .onSuccess { onResult(it.data) }
                .onFailure { onResult(emptyList()) }
        }
    }
}

/* ===================================================================
   收藏 / 历史
   =================================================================== */
