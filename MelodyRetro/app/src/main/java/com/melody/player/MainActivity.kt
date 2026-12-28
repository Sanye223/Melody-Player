package com.melody.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melody.player.data.AppSettings
import com.melody.player.data.SettingsRepository
import com.melody.player.playback.PlayerManager
import com.melody.player.ui.AppRoot
import com.melody.player.ui.theme.MelodyTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PlayerManager.init(applicationContext)

        setContent {
            val context = LocalContext.current
            val settingsFlow = remember { SettingsRepository.settings(context.applicationContext) }
            val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val playerState by PlayerManager.state.collectAsStateWithLifecycle()

            MelodyTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
                amoledBlack = settings.amoledBlack,
                useManropeFont = settings.useManropeFont,
                accentColor = settings.accentColor,
                wallpaperAccent = settings.wallpaperAccent,
                desaturatedColor = settings.desaturatedColor,
                adaptiveColorApp = settings.adaptiveColorApp,
                // 「全应用封面取色」跟随当前播放歌曲的专辑封面；没有播放内容时为 0（不取色）
                coverAlbumId = playerState.current?.albumId ?: 0L,
            ) {
                AppRoot(settings = settings)
            }
        }
    }
}
