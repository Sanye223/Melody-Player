package com.melody.player

import android.app.Application
import com.melody.player.data.model.ArtworkUris
import com.melody.player.playback.PlayerManager
import com.melody.player.ui.i18n.AppLanguage

class MelodyApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // 多语言：先按系统语言解析 auto，之后 AppRoot 拿到用户设置再 setLanguage 覆盖。
        AppLanguage.init(this)
        ArtworkUris.init(this)
        PlayerManager.init(this)
    }
}
