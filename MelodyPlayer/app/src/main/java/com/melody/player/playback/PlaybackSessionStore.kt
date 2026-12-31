package com.melody.player.playback

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

/** 「上次播放续播」的独立 DataStore 文件，与设置（melody_settings）分开存放。 */
private val Context.playbackSessionDataStore by preferencesDataStore(name = "playback_session")

/**
 * 上次播放会话的持久化：独立文件 `playback_session`、单个字符串键 `session`（JSON）。
 *
 * 读写都做静默降级：DataStore 文件损坏 / IO 失败时不抛异常，读返回 null、写/清空忽略失败，
 * 不影响播放与启动流程。编码 / 清洗规则见 [encodePlaybackSession] / [decodePlaybackSession]。
 */
object PlaybackSessionStore {

    private val KEY_SESSION = stringPreferencesKey("session")

    /** 读取上次保存的会话；没有记录、数据损坏或读取失败时返回 null。 */
    suspend fun load(context: Context): PlaybackSession? {
        return try {
            val prefs = context.playbackSessionDataStore.data
                .catch { throwable ->
                    if (throwable is IOException) emit(emptyPreferences()) else throw throwable
                }
                .first()
            decodePlaybackSession(prefs[KEY_SESSION])
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** 保存会话（覆盖上一次）；写入失败时静默忽略。 */
    suspend fun save(context: Context, session: PlaybackSession) {
        try {
            val encoded = encodePlaybackSession(session)
            context.playbackSessionDataStore.edit { prefs ->
                prefs[KEY_SESSION] = encoded
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 静默降级：续播只是增强功能，写失败不影响正常播放
        }
    }

    /** 清除已保存的会话（例如关闭续播开关或用户主动清空队列）；失败时静默忽略。 */
    suspend fun clear(context: Context) {
        try {
            context.playbackSessionDataStore.edit { prefs ->
                prefs.remove(KEY_SESSION)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 静默降级
        }
    }
}
