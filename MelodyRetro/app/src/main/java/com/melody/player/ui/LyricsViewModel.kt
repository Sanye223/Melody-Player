package com.melody.player.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.melody.player.data.LyricRepository
import com.melody.player.data.ManualLyricsImportResult
import com.melody.player.data.ManualLyricsRepository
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

/** 手动导入 / 移除歌词的一次性提示，界面收到后弹 Toast 并调用 [LyricsViewModel.consumeNotice]。 */
sealed interface LyricsNotice {
    data class Imported(val trackId: Long) : LyricsNotice
    data class ImportFailed(val trackId: Long, val message: String) : LyricsNotice
    data class Removed(val trackId: Long) : LyricsNotice
    data class RemoveFailed(val trackId: Long, val message: String) : LyricsNotice
}

class LyricsViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(LyricsUiState())
    val state: StateFlow<LyricsUiState> = _state.asStateFlow()

    private val _notice = MutableStateFlow<LyricsNotice?>(null)
    val notice: StateFlow<LyricsNotice?> = _notice.asStateFlow()

    private var job: Job? = null
    private var lastQuery: LyricsQuery? = null
    private var lastOnlineEnabled: Boolean = true
    private var requestSeq: Long = 0L

    fun load(query: LyricsQuery, onlineEnabled: Boolean, forceRefresh: Boolean = false) {
        val key = "${query.id}|${query.title}|$onlineEnabled"
        // 同一首歌、同样的在线开关且不是强制重试：无论正在加载还是已有结果都直接返回。
        // 否则页面切换/重组时会把正在跑的请求取消，取消异常又被当成“歌词加载失败”。
        if (!forceRefresh && key == _state.value.queryKey) return

        lastQuery = query
        lastOnlineEnabled = onlineEnabled
        job?.cancel()
        val seq = ++requestSeq
        job = viewModelScope.launch {
            _state.value = LyricsUiState(loading = true, queryKey = key)
            try {
                val result = LyricRepository.load(getApplication(), query, onlineEnabled, forceRefresh)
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
