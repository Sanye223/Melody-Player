package com.melody.player.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.melody.player.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

private const val SCROLL_SAVE_DEBOUNCE_MS = 200L

/**
 * 记住并恢复主页面列表的滚动位置：进入时从 DataStore 恢复首项下标与像素偏移，
 * 滚动停稳 200ms 后写入；离开组合时再兜底保存一次，避免刚滚完就切页丢位置。
 */
@Composable
fun rememberPersistedListState(route: String): LazyListState {
    val context = LocalContext.current.applicationContext
    val state = rememberLazyListState()
    LaunchedEffect(route) {
        var restored = false
        val saved = SettingsRepository.scrollPosition(context, route)
        if (saved != null && (saved.index > 0 || saved.offset > 0)) {
            try {
                state.scrollToItem(saved.index, saved.offset)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 媒体库变小或记录越界时忽略旧位置，从头开始
            }
        }
        restored = true
        try {
            snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collectLatest { (index, offset) ->
                    delay(SCROLL_SAVE_DEBOUNCE_MS)
                    SettingsRepository.setScrollPosition(context, route, index, offset)
                }
        } finally {
            if (restored) {
                val index = state.firstVisibleItemIndex
                val offset = state.firstVisibleItemScrollOffset
                withContext(NonCancellable) {
                    runCatching { SettingsRepository.setScrollPosition(context, route, index, offset) }
                }
            }
        }
    }
    return state
}

/** 同 [rememberPersistedListState]，用于网格布局的主页面。 */
@Composable
fun rememberPersistedGridState(route: String): LazyGridState {
    val context = LocalContext.current.applicationContext
    val state = rememberLazyGridState()
    LaunchedEffect(route) {
        var restored = false
        val saved = SettingsRepository.scrollPosition(context, route)
        if (saved != null && (saved.index > 0 || saved.offset > 0)) {
            try {
                state.scrollToItem(saved.index, saved.offset)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 记录越界时忽略旧位置
            }
        }
        restored = true
        try {
            snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collectLatest { (index, offset) ->
                    delay(SCROLL_SAVE_DEBOUNCE_MS)
                    SettingsRepository.setScrollPosition(context, route, index, offset)
                }
        } finally {
            if (restored) {
                val index = state.firstVisibleItemIndex
                val offset = state.firstVisibleItemScrollOffset
                withContext(NonCancellable) {
                    runCatching { SettingsRepository.setScrollPosition(context, route, index, offset) }
                }
            }
        }
    }
    return state
}
