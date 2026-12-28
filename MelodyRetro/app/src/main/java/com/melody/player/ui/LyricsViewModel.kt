package com.melody.player.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.melody.player.data.LyricRepository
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

class LyricsViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(LyricsUiState())
    val state: StateFlow<LyricsUiState> = _state.asStateFlow()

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
}
