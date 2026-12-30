package com.melody.player.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.melody.player.data.LibraryData
import com.melody.player.data.MediaLibraryRepository
import com.melody.player.data.model.Album
import com.melody.player.data.model.Artist
import com.melody.player.data.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val loading: Boolean = true,
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val error: String? = null,
    /** 原始扫描结果中的全部父目录（不受时长 / 排除过滤影响），供设置页选择排除文件夹。 */
    val folders: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = !loading && tracks.isEmpty()
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MediaLibraryRepository(application)
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    private var loadedSortOrder = -1
    private var loadedMinDurationMs = -1L
    private var loadedExcludedDirs: Set<String> = emptySet()
    private var loadedOnce = false
    private var loadGeneration = 0

    /**
     * 重新扫描媒体库。
     *
     * 排序方式、最短时长或排除目录任一变化都会触发重新加载；三者都没变且上次成功时跳过。
     * 旧调用 `refresh(order)` / `refresh(order, force = true)` 仍然可用。
     */
    fun refresh(
        sortOrder: Int,
        minDurationMs: Long = MediaLibraryRepository.DEFAULT_MIN_DURATION_MS,
        excludedDirs: Set<String> = emptySet(),
        force: Boolean = false,
    ) {
        if (!force &&
            loadedOnce &&
            loadedSortOrder == sortOrder &&
            loadedMinDurationMs == minDurationMs &&
            loadedExcludedDirs == excludedDirs &&
            _state.value.error == null
        ) return
        loadedSortOrder = sortOrder
        loadedMinDurationMs = minDurationMs
        loadedExcludedDirs = excludedDirs
        // 新参数一旦发起加载，旧的缓存结果不再算「已加载」，失败后下一次调用会重试
        loadedOnce = false
        val generation = ++loadGeneration
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                repository.load(
                    sortOrder = sortOrder,
                    minDurationMs = minDurationMs,
                    excludedDirs = excludedDirs,
                )
            }
                .onSuccess { data: LibraryData ->
                    // 连续快速调整设置时只接受最后一次请求的结果，避免慢的旧扫描覆盖新设置
                    if (generation != loadGeneration) return@onSuccess
                    loadedOnce = true
                    _state.value = LibraryUiState(
                        loading = false,
                        tracks = data.tracks,
                        albums = data.albums,
                        artists = data.artists,
                        folders = data.folders,
                    )
                }
                .onFailure { throwable ->
                    if (generation != loadGeneration) return@onFailure
                    _state.update {
                        it.copy(
                            loading = false,
                            error = throwable.message ?: "读取媒体库失败",
                        )
                    }
                }
        }
    }
}
