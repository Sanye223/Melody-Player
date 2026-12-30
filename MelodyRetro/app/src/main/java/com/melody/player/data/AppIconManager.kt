package com.melody.player.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import com.melody.player.R

/** 可切换的应用图标款式：每款对应一个启用的 launcher activity-alias。 */
enum class AppIconVariant(
    val id: String,
    val alias: String,
    /** 图标底色（ARGB），用于设置页预览。 */
    val backgroundArgb: Int,
    /** 前景矢量图（108dp，含同色系圆底与音符），用于设置页预览。 */
    val foregroundRes: Int,
) {
    BLUE(
        "blue",
        "com.melody.player.IconBlue",
        0xFFC9EBFF.toInt(),
        R.drawable.ic_launcher_foreground_blue,
    ),
    PURPLE(
        "purple",
        "com.melody.player.IconPurple",
        0xFFE4D7FF.toInt(),
        R.drawable.ic_launcher_foreground_purple,
    ),
    DARK(
        "dark",
        "com.melody.player.IconDark",
        0xFF1B2430.toInt(),
        R.drawable.ic_launcher_foreground_dark,
    ),
    MONO(
        "mono",
        "com.melody.player.IconMono",
        0xFFFFFFFF.toInt(),
        R.drawable.ic_launcher_foreground_mono,
    ),
}

object AppIconManager {

    @Volatile
    private var pendingTarget: String? = null

    val variants: List<AppIconVariant> = AppIconVariant.entries

    fun variantFor(id: String): AppIconVariant =
        variants.firstOrNull { it.id == id } ?: AppIconVariant.BLUE

    /**
     * 切换桌面图标：启用目标 alias，并把主界面挪到目标 alias 的新任务，最后禁用旧 alias。
     *
     * 禁用正在承载当前任务的旧 alias 时，系统会移除旧任务；如果只禁用不重建，应用会直接
     * 退回桌面（看起来像闪退）。这里先用 FLAG_ACTIVITY_MULTIPLE_TASK 创建以目标 alias 为
     * 根意图的新任务，再禁用旧 alias，旧任务被移除时新任务已经在前台。
     */
    fun apply(context: Context, id: String) {
        val target = variantFor(id)
        // 新任务启动后也会触发一次 apply；同一个目标正在切换中时直接忽略，避免重复建任务
        if (pendingTarget == target.id) return
        pendingTarget = target.id
        val pm = context.packageManager
        val appContext = context.applicationContext ?: context
        val switching = currentVariant(appContext) != target
        val mainHandler = Handler(Looper.getMainLooper())
        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(appContext.packageName, target.alias),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        val disableOthers = {
            runCatching {
                variants.filter { it != target }.forEach { variant ->
                    pm.setComponentEnabledSetting(
                        ComponentName(appContext.packageName, variant.alias),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
            if (pendingTarget == target.id) pendingTarget = null
            Unit
        }
        if (switching) {
            runCatching {
                val relaunch = Intent().apply {
                    component = ComponentName(appContext.packageName, target.alias)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                }
                appContext.startActivity(relaunch)
            }
            // 等新任务起来后再禁用旧别名，旧任务被系统移除时不会影响新任务
            mainHandler.postDelayed(disableOthers, 250L)
        } else {
            disableOthers()
        }
    }

    /** 当前已启用的图标款式（用于界面高亮，默认蓝）。 */
    fun currentVariant(context: Context): AppIconVariant {
        val pm = context.packageManager
        val enabled = variants.firstOrNull { variant ->
            runCatching {
                pm.getComponentEnabledSetting(ComponentName(context.packageName, variant.alias)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }.getOrDefault(false)
        }
        return enabled ?: AppIconVariant.BLUE
    }
}
