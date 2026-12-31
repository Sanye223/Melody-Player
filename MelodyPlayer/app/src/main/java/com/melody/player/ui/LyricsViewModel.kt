package com.melody.player.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.melody.player.data.LyricRepository
import com.melody.player.data.ManualLyricsImportResult
import com.melody.player.data.ManualLyricsRepository
import com.melody.player.data.lyrics.LyricsCandidate
import com.melody.player.data.lyrics.LyricsSearch
import com.melody.player.data.model.LyricsQuery
import com.melody.player.data.model.LyricsResult
import com.melody.player.data.model.LyricsSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LyricsUiState(
    val loading: Boolean = false,
    val result: LyricsResult = LyricsResult(null, LyricsSource.NONE),
    val queryKey: String? = null,
)

/** 歌词搜索弹层的状态。 */
data class LyricsSearchUiState(
    val visible: Boolean = false,
    val trackId: Long = 0L,
    val title: String = "",
    val artist: String = "",
    val searching: Boolean = false,
    val applying: Boolean = false,
    val results: List<LyricsCandidate> = emptyList(),
    val message: String? = null,
    val searched: Boolean = false,
)

/** 手动导入 / 移除 / 应用搜索歌词的一次性提示，界面收到后弹 Toast 并调用 [LyricsViewModel.consumeNotice]。 */
sealed interface LyricsNotice {
    data class Imported(val trackId: Long) : LyricsNotice
    data class ImportFailed(val trackId: Long, val message: String) : LyricsNotice
    data class Removed(val trackId: Long) : LyricsNotice
    data class RemoveFailed(val trackId: Long, val message: String) : LyricsNotice
    data class Applied(val trackId: Long) : LyricsNotice
    data class ApplyFailed(val trackId: Long, val message: String) : LyricsNotice
}

class LyricsViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(LyricsUiState())
    val state: StateFlow<LyricsUiState> = _state.asStateFlow()

    private val _searchState = MutableStateFlow(LyricsSearchUiState())
    val searchState: StateFlow<LyricsSearchUiState> = _searchState.asStateFlow()

    private val _notice = MutableStateFlow<LyricsNotice?>(null)
    val notice: StateFlow<LyricsNotice?> = _notice.asStateFlow()

    private var job: Job? = null
    private var searchJob: Job? = null
    private var lastQuery: LyricsQuery? = null
    private var lastOnlineEnabled: Boolean = true
    private var requestSeq: Long = 0L

    fun load(query: LyricsQuery, onlineEnabled: Boolean, forceRefresh: Boolean = false) {
        val key = "${query.id}|${query.title}|$onlineEnabled"
        // 同一首歌、同样的在线开关且不是强制重试：无论正在加载还是已有结果都直接返回。
        // 否则页面切换/重组时会把正在跑的请求取消，取消异常又被当成“歌词加载失败”。
        if (!forceRefresh && key == _state.value.queryKey) return

        val trackChanged = lastQuery?.id != query.id
        lastQuery = query
        lastOnlineEnabled = onlineEnabled
        if (trackChanged) {
            searchJob?.cancel()
            _searchState.value = LyricsSearchUiState()
        }
        job?.cancel()
        val seq = ++requestSeq
        job = viewModelScope.launch {
            _state.value = LyricsUiState(loading = true, queryKey = key)
            try {
                val result = LyricRepository.load(
                    context = getApplication(),
                    query = query,
                    onlineEnabled = onlineEnabled,
                    forceRefresh = forceRefresh,
                ) { partial ->
                    // 渐进显示：先到的行级歌词（缓存或在线竞速先到）立刻交出，
                    // 后台逐字结果稍后通过最终返回值无缝替换。旧请求的迟到结果不能覆盖当前歌曲。
                    if (seq == requestSeq && !partial.isEmpty) {
                        _state.value = LyricsUiState(loading = false, result = partial, queryKey = key)
                    }
                }
                // 被取消的旧请求可能因阻塞 IO 晚一点才返回，绝不能覆盖当前请求的结果。
                if (seq == requestSeq) {
                    _state.value = LyricsUiState(loading = false, result = result, queryKey = key)
                }
            } catch (cancellation: CancellationException) {
                // 切歌 / 关闭面板导致的取消不是错误，也不应该显示“加载失败”。
                throw cancellation
            } catch (throwable: Exception) {
                if (seq == requestSeq) {
                    _state.value = LyricsUiState(
                        loading = false,
                        result = LyricsResult(
                            lyrics = null,
                            source = LyricsSource.NONE,
                            message = "歌词加载失败：${throwable.javaClass.simpleName}",
                        ),
                        queryKey = key,
                    )
                }
            }
        }
    }

    fun retry() {
        lastQuery?.let { load(it, lastOnlineEnabled, forceRefresh = true) }
    }

    // ------------------------------------------------------------------ 歌词搜索

    /** 打开歌词搜索弹层，默认填入当前歌曲的歌名与歌手。 */
    fun openLyricsSearch() {
        val query = lastQuery ?: return
        searchJob?.cancel()
        _searchState.value = LyricsSearchUiState(
            visible = true,
            trackId = query.id,
            title = query.title,
            artist = query.artist,
        )
    }

    fun closeLyricsSearch() {
        searchJob?.cancel()
        _searchState.value = _searchState.value.copy(
            visible = false,
            searching = false,
            applying = false,
        )
    }

    fun updateSearchTitle(value: String) {
        _searchState.value = _searchState.value.copy(title = value, message = null)
    }

    fun updateSearchArtist(value: String) {
        _searchState.value = _searchState.value.copy(artist = value, message = null)
    }

    fun submitLyricsSearch() {
        val query = lastQuery ?: return
        val current = _searchState.value
        if (!current.visible || current.trackId != query.id) return
        val title = current.title.trim()
        val artist = current.artist.trim()
        if (title.isEmpty()) {
            _searchState.value = current.copy(message = "请输入歌名", searched = true, results = emptyList())
            return
        }
        searchJob?.cancel()
        _searchState.value = current.copy(
            searching = true,
            results = emptyList(),
            message = null,
            searched = true,
        )
        searchJob = viewModelScope.launch {
            try {
                val outcome = LyricsSearch.search(
                    title = title,
                    artist = artist,
                    album = query.album,
                    durationMs = query.durationMs,
                )
                val latest = _searchState.value
                if (latest.trackId != query.id) return@launch
                _searchState.value = latest.copy(
                    searching = false,
                    results = outcome.candidates,
                    message = outcome.message,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Exception) {
                val latest = _searchState.value
                if (latest.trackId == query.id) {
                    _searchState.value = latest.copy(
                        searching = false,
                        message = "歌词搜索失败：${throwable.javaClass.simpleName}",
                    )
                }
            }
        }
    }

    /** 把搜索结果应用到打开弹层时的那首歌（即使期间切歌也不会写错曲目）。 */
    fun applyLyricsCandidate(candidate: LyricsCandidate) {
        val current = _searchState.value
        val trackId = current.trackId
        if (!current.visible || trackId <= 0L || current.applying) return
        val app = getApplication<Application>()
        _searchState.value = current.copy(applying = true, message = null)
        viewModelScope.launch {
            val result = runCatching {
                ManualLyricsRepository.saveSelectedText(app, trackId, candidate.text)
            }.getOrElse {
                ManualLyricsImportResult.Failure(it.message ?: it.javaClass.simpleName)
            }
            when (result) {
                is ManualLyricsImportResult.Success -> {
                    _notice.value = LyricsNotice.Applied(trackId)
                    if (_searchState.value.trackId == trackId) {
                        _searchState.value = LyricsSearchUiState()
                    }
                    refreshIfStillShowing(trackId)
                }
                is ManualLyricsImportResult.Failure -> {
                    val latest = _searchState.value
                    if (latest.trackId == trackId) {
                        _searchState.value = latest.copy(
                            applying = false,
                            message = "应用歌词失败：${result.message}",
                        )
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ 手动导入 / 移除

    /**
     * 把手动选择的 .lrc 导入到当前歌曲，成功后强制刷新歌词（走 [retry] 的请求序号/取消语义）。
     *
     * 导入的 IO 在 viewModelScope 里跑，用户滑走歌词页也不会被取消；只有导入完成时
     * 用户仍停留在同一首歌上，才会刷新歌词，避免把切歌后正在进行的请求顶掉。
     */
    fun importManualLyrics(trackId: Long, uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            when (val result = ManualLyricsRepository.importFromUri(app, trackId, uri)) {
                is ManualLyricsImportResult.Success -> {
                    _notice.value = LyricsNotice.Imported(trackId)
                    refreshIfStillShowing(trackId)
                }
                is ManualLyricsImportResult.Failure -> {
                    _notice.value = LyricsNotice.ImportFailed(trackId, result.message)
                }
            }
        }
    }

    /**
     * 移除某首歌的手动歌词；成功后强制刷新歌词，让同名本地文件 / 内嵌 / 在线源重新接管。
     */
    fun removeManualLyrics(trackId: Long) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            if (ManualLyricsRepository.delete(app, trackId)) {
                _notice.value = LyricsNotice.Removed(trackId)
                refreshIfStillShowing(trackId)
            } else {
                _notice.value = LyricsNotice.RemoveFailed(trackId, "删除手动歌词文件失败，请重试")
            }
        }
    }

    /** 界面弹完 Toast 后调用，清掉一次性提示（避免页面重建时重复弹）。 */
    fun consumeNotice() {
        _notice.value = null
    }

    /** 只有当前歌词页对应的还是这首歌（且确实加载过）时才强制刷新。 */
    private fun refreshIfStillShowing(trackId: Long) {
        if (lastQuery?.id == trackId) retry()
    }
}
