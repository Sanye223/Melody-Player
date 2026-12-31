package com.melody.player.ui.components

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.melody.player.data.model.Track
import com.melody.player.ui.i18n.AppLanguage

/** 一条应用内轻提示：文案先经运行时语言包翻译，再原样展示。 */
internal fun showAppToast(context: Context, message: String) {
    Toast.makeText(context, AppLanguage.translate(message), Toast.LENGTH_SHORT).show()
}

/**
 * 分享音频文件本身：content:// Uri + 读权限授予，由系统选择目标应用。
 * 与歌曲菜单里的「分享歌曲文件」保持同一套行为。
 */
internal fun shareTrackAudio(context: Context, track: Track) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, track.uri)
        // 带上 ClipData 与读权限，Chooser 会把授权一并转发给目标应用
        clipData = ClipData.newUri(context.contentResolver, track.title, track.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    if (!startShareChooser(context, intent, "分享歌曲文件")) {
        showAppToast(context, "没有可用的分享应用")
    }
}

/** 分享文字信息：「正在听：歌名 - 歌手」。 */
internal fun shareTrackInfo(context: Context, track: Track) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(
            Intent.EXTRA_TEXT,
            AppLanguage.translate(SongMenuLogic.shareText(track.title, track.artist)),
        )
        putExtra(Intent.EXTRA_SUBJECT, track.title)
    }
    if (!startShareChooser(context, intent, "分享歌曲信息")) {
        showAppToast(context, "没有可用的分享应用")
    }
}

/** 拉起系统分享选择器；没有可用目标（或上下文不合法）时返回 false。 */
private fun startShareChooser(context: Context, target: Intent, title: String): Boolean {
    return runCatching {
        val chooser = Intent.createChooser(target, AppLanguage.translate(title))
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }.isSuccess
}
