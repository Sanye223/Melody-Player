package com.melody.player.ui.screens

import android.os.Build
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.rounded.Bedtime as FilledBedtime
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import com.melody.player.ui.i18n.Text
import com.melody.player.ui.i18n.AppLanguage
import com.melody.player.data.PlayerActionButtons
import com.melody.player.ui.components.playerActionLabel
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt
import com.melody.player.BuildConfig
import com.melody.player.data.AppIconManager
import com.melody.player.data.AppSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melody.player.data.SettingsRepository
import com.melody.player.data.artwork.ArtworkBackfill
import com.melody.player.playback.SleepTimerMode
import com.melody.player.playback.SleepTimerState
import com.melody.player.playback.sleepTimerSummary
import com.melody.player.ui.NoInsets
import com.melody.player.ui.components.LyricLayout
import com.melody.player.ui.components.SleepTimerDialog
import com.melody.player.ui.theme.AppearanceOption
import com.melody.player.ui.theme.AppearanceOptions
import kotlinx.coroutines.launch

/** 设置首页：按类型归类的二级菜单入口，每行带图标、标题、当前值摘要与右箭头。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    songCount: Int,
    hasNewVersion: Boolean,
    onOpenAppearance: () -> Unit,
    onOpenPlayback: () -> Unit,
    onOpenPlaybackSettings: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenBackup: () -> Unit,
    onLanguage: (String) -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit,
) {
    var showLanguagePicker by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsGroup {
                    EntryRow(
                        icon = Icons.Rounded.Palette,
                        title = "外观",
                        summary = themeModeLabel(settings.themeMode),
                        onClick = onOpenAppearance,
                    )
                }
            }

            item {
                SettingsGroup {
                    EntryRow(
                        icon = Icons.Rounded.Slideshow,
                        title = "播放页外观",
                        summary = AppearanceOptions.labelOf(
                            AppearanceOptions.playbackThemes,
                            settings.playbackTheme,
                        ),
                        onClick = onOpenPlayback,
                    )
                }
            }

            item {
                SettingsGroup {
                    EntryRow(
                        icon = Icons.Rounded.Tune,
                        title = "播放",
                        summary = "速度 ${formatPlaybackSpeed(settings.playbackSpeed)} · " +
                            "音调 ${signedSemitones(settings.playbackPitchSemitones)} 半音",
                        onClick = onOpenPlaybackSettings,
                    )
                }
            }

            item {
                SettingsGroup {
                    EntryRow(
                        icon = Icons.Rounded.Notes,
                        title = "歌词设置",
                        summary = "歌词字号 ${(settings.lyricFontScale * 100).roundToInt()}%",
                        onClick = onOpenLyrics,
                    )
                }
            }

            item {
                SettingsGroup {
                    EntryRow(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "媒体库",
                        summary = "已扫描到 $songCount 首本地歌曲",
                        onClick = onOpenLibrary,
                    )
                }
            }

            item {
                SettingsGroup {
                    EntryRow(
                        icon = Icons.Rounded.Backup,
                        title = "备份与恢复",
                        summary = "导出或恢复设置、歌单与播放历史",
                        onClick = onOpenBackup,
                    )
                }
            }

            item {
                SettingsGroup {
                    EntryRow(
                        icon = Icons.Rounded.Language,
                        title = "语言",
                        summary = languageLabel(settings.language),
                        onClick = { showLanguagePicker = true },
                    )
                }
            }

            item {
                SettingsGroup {
                    EntryRow(
                        icon = Icons.Rounded.Info,
                        title = "关于",
                        summary = if (hasNewVersion) {
                            "有新版本 v${settings.latestKnownVersion}"
                        } else {
                            "版本 ${BuildConfig.VERSION_NAME}"
                        },
                        summaryColor = if (hasNewVersion) MaterialTheme.colorScheme.primary else null,
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }

    if (showLanguagePicker) {
        LanguagePickerDialog(
            selectedTag = settings.language,
            onSelect = onLanguage,
            onDismiss = { showLanguagePicker = false },
        )
    }
}

/** 分类子页的通用骨架：返回箭头 + 标题 + 可滚动内容。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSubScreen(
    title: String,
    onBack: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        content(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        )
    }
}

/** 外观：主题模式、动态取色、配色开关、自定义主色与首页网格样式。 */
@Composable
fun AppearanceSettingsScreen(
    settings: AppSettings,
    onThemeMode: (Int) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onAmoledBlack: (Boolean) -> Unit,
    onUseManropeFont: (Boolean) -> Unit,
    onWallpaperAccent: (Boolean) -> Unit,
    onDesaturatedColor: (Boolean) -> Unit,
    onAdaptiveColorApp: (Boolean) -> Unit,
    onAccentColor: (Int) -> Unit,
    onHomeArtistGridStyle: (Int) -> Unit,
    onHomeAlbumGridStyle: (Int) -> Unit,
    onShowHomeBanner: (Boolean) -> Unit,
    onShowHomeSuggestions: (Boolean) -> Unit,
    onAppIcon: (String) -> Unit,
    onBack: () -> Unit,
) {
    var optionPicker by remember { mutableStateOf<OptionPickerState?>(null) }
    var showAccentColors by remember { mutableStateOf(false) }

    SettingsSubScreen(title = "外观", onBack = onBack) { modifier ->
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsGroup {
                    Text(
                        text = "主题模式",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.Settings,
                        title = "跟随系统",
                        selected = settings.themeMode == SettingsRepository.THEME_SYSTEM,
                        onClick = { onThemeMode(SettingsRepository.THEME_SYSTEM) },
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.LightMode,
                        title = "浅色",
                        selected = settings.themeMode == SettingsRepository.THEME_LIGHT,
                        onClick = { onThemeMode(SettingsRepository.THEME_LIGHT) },
                    )
                    ChoiceRow(
                        icon = Icons.Rounded.DarkMode,
                        title = "深色",
                        selected = settings.themeMode == SettingsRepository.THEME_DARK,
                        onClick = { onThemeMode(SettingsRepository.THEME_DARK) },
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = supportsDynamicColor()) {
                                if (supportsDynamicColor()) onDynamicColor(!settings.dynamicColor)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("动态取色", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (supportsDynamicColor()) {
                                    "使用壁纸生成的 Material You 配色"
                                } else {
                                    "需要 Android 12 及以上系统"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.dynamicColor && supportsDynamicColor(),
                            onCheckedChange = { if (supportsDynamicColor()) onDynamicColor(it) },
                            enabled = supportsDynamicColor(),
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SwitchRow(
                        icon = Icons.Rounded.DarkMode,
                        title = "纯黑 AMOLED 主题",
                        summary = "仅深色模式下生效，使用纯黑背景",
                        checked = settings.amoledBlack,
                        onCheckedChange = onAmoledBlack,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SwitchRow(
                        icon = Icons.Rounded.TextFields,
                        title = "Manrope 字体",
                        summary = "使用 Manrope 字体显示界面文字",
                        checked = settings.useManropeFont,
                        onCheckedChange = onUseManropeFont,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SwitchRow(
                        icon = Icons.Rounded.Wallpaper,
                        title = "从壁纸提取强调色",
                        summary = "使用系统壁纸提取的颜色作为强调色",
                        checked = settings.wallpaperAccent,
                        onCheckedChange = onWallpaperAccent,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SwitchRow(
                        icon = Icons.Rounded.Contrast,
                        title = "深色模式降低饱和度",
                        summary = "深色模式下让界面配色更柔和",
                        checked = settings.desaturatedColor,
                        onCheckedChange = onDesaturatedColor,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SwitchRow(
                        icon = Icons.Rounded.ColorLens,
                        title = "整个 App 跟随封面取色",
                        summary = "播放时让整个 App 主色跟随当前专辑封面",
                        checked = settings.adaptiveColorApp,
                        onCheckedChange = onAdaptiveColorApp,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    ValueRow(
                        icon = Icons.Rounded.Palette,
                        title = "自定义主色",
                        value = accentColorLabel(settings.accentColor),
                        valueSwatch = if (settings.accentColor == 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color(settings.accentColor)
                        },
                        onClick = { showAccentColors = true },
                    )
                }
            }

            item { SectionTitle("应用图标") }

            item {
                SettingsGroup {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "选择桌面图标样式",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "切换后桌面图标会刷新，应用可能重启",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AppIconManager.variants.forEach { variant ->
                                val selected = settings.appIcon == variant.id
                                val label = appIconLabel(variant.id)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onAppIcon(variant.id) }
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .then(
                                                if (selected) {
                                                    Modifier.border(
                                                        2.dp,
                                                        MaterialTheme.colorScheme.primary,
                                                        RoundedCornerShape(18.dp),
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .padding(3.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(variant.backgroundArgb)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            ComposeImage(
                                                painter = painterResource(variant.foregroundRes),
                                                contentDescription = label,
                                                modifier = Modifier.requiredSize(78.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { SectionTitle("网格样式") }

            item {
                SettingsGroup {
                    ValueRow(
                        icon = Icons.Rounded.GridView,
                        title = "首页艺术家样式",
                        value = AppearanceOptions.labelOf(
                            AppearanceOptions.homeGridStyles,
                            settings.homeArtistGridStyle,
                        ),
                        onClick = {
                            optionPicker = OptionPickerState(
                                title = "首页艺术家样式",
                                options = AppearanceOptions.homeGridStyles,
                                selectedId = settings.homeArtistGridStyle,
                                onSelect = onHomeArtistGridStyle,
                            )
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    ValueRow(
                        icon = Icons.Rounded.GridView,
                        title = "首页专辑样式",
                        value = AppearanceOptions.labelOf(
                            AppearanceOptions.homeGridStyles,
                            settings.homeAlbumGridStyle,
                        ),
                        onClick = {
                            optionPicker = OptionPickerState(
                                title = "首页专辑样式",
                                options = AppearanceOptions.homeGridStyles,
                                selectedId = settings.homeAlbumGridStyle,
                                onSelect = onHomeAlbumGridStyle,
                            )
                        },
                    )
                }
            }

            item {
                SettingsGroup {
                    SwitchRow(
                        icon = Icons.Rounded.Wallpaper,
                        title = "显示首页横幅",
                        summary = "关闭后只显示头像、问候语与昵称",
                        checked = settings.showHomeBanner,
                        onCheckedChange = onShowHomeBanner,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    SwitchRow(
                        icon = Icons.Rounded.ViewCarousel,
                        title = "显示新音乐混音",
                        summary = "优先展示还没听过或很久没听的歌曲",
                        checked = settings.showHomeSuggestions,
                        onCheckedChange = onShowHomeSuggestions,
                    )
                }
            }
        }
    }

    if (showAccentColors) {
        AccentColorDialog(
            selectedArgb = settings.accentColor,
            onSelect = onAccentColor,
            onDismiss = { showAccentColors = false },
        )
    }

    optionPicker?.let { picker ->
        OptionPickerDialog(
            title = picker.title,
            options = picker.options,
            selectedId = picker.selectedId,
            onSelect = picker.onSelect,
            onDismiss = { optionPicker = null },
        )
    }
}

/** 播放页外观：播放页主题、封面切换动效、雪花/模糊以及正在播放相关信息。 */
@Composable
fun PlaybackAppearanceSettingsScreen(
    settings: AppSettings,
    sleepTimer: SleepTimerState,
    onSetSleepTimer: (SleepTimerMode) -> Unit,
    onSetSleepTimerCustom: (Int) -> Unit,
    onShowTrackInfo: (Boolean) -> Unit,
    onPlaybackTheme: (Int) -> Unit,
    onAlbumCoverTransform: (Int) -> Unit,
    onCarouselEffect: (Boolean) -> Unit,
    onSnowfall: (Boolean) -> Unit,
    onBlurAmount: (Int) -> Unit,
    onOpenActionButtons: () -> Unit,
    onBack: () -> Unit,
) {
    var showSleepTimer by remember { mutableStateOf(false) }
    var optionPicker by remember { mutableStateOf<OptionPickerState?>(null) }
    val actionButtons = remember(settings.playerActionButtons) {
        PlayerActionButtons.sanitize(settings.playerActionButtons)
    }
    val languageTag = AppLanguage.currentTag.value
    val actionButtonsSummary = remember(actionButtons, languageTag) {
        if (actionButtons.isEmpty()) {
            AppLanguage.translate("已隐藏")
        } else {
            actionButtons.joinToString(" · ") { action ->
                AppLanguage.translate(playerActionLabel(action))
            }
        }
    }

    SettingsSubScreen(title = "播放页外观", onBack = onBack) { modifier ->
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsGroup {
                    ValueRow(
                        icon = Icons.Rounded.Slideshow,
                        title = "播放页主题",
                        value = AppearanceOptions.labelOf(
                            AppearanceOptions.playbackThemes,
                            settings.playbackTheme,
                        ),
                        onClick = {
                            optionPicker = OptionPickerState(
                                title = "播放页主题",
                                options = AppearanceOptions.playbackThemes,
                                selectedId = settings.playbackTheme,
                                onSelect = onPlaybackTheme,
                            )
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    ValueRow(
                        icon = Icons.Rounded.Animation,
                        title = "封面切换动效",
                        value = AppearanceOptions.labelOf(
                            AppearanceOptions.coverTransforms,
                            settings.albumCoverTransform,
                        ),
                        onClick = {
                            optionPicker = OptionPickerState(
                                title = "封面切换动效",
                                options = AppearanceOptions.coverTransforms,
                                selectedId = settings.albumCoverTransform,
                                onSelect = onAlbumCoverTransform,
                            )
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SwitchRow(
                        icon = Icons.Rounded.ViewCarousel,
                        title = "封面轮播效果",
                        summary = "在播放页两侧露出相邻的专辑封面",
                        checked = settings.carouselEffect,
                        onCheckedChange = onCarouselEffect,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SwitchRow(
                        icon = Icons.Rounded.AcUnit,
                        title = "雪花效果",
                        summary = "在播放页显示飘落的雪花",
                        checked = settings.snowfall,
                        onCheckedChange = onSnowfall,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        SettingSlider(
                            title = "模糊强度",
                            valueLabel = "${settings.blurAmount} / " +
                                "${SettingsRepository.MAX_BLUR_AMOUNT}",
                            value = settings.blurAmount.toFloat(),
                            range = SettingsRepository.MIN_BLUR_AMOUNT.toFloat()..
                                SettingsRepository.MAX_BLUR_AMOUNT.toFloat(),
                            steps = SettingsRepository.MAX_BLUR_AMOUNT -
                                SettingsRepository.MIN_BLUR_AMOUNT - 1,
                            onChange = { onBlurAmount(it.roundToInt()) },
                        )
                        Text(
                            text = "模糊主题下的背景模糊程度，0 表示不模糊",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SectionTitle("正在播放") }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onShowTrackInfo(!settings.showTrackInfo) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("歌曲信息", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "在播放界面显示文件格式、比特率与采样频率",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.showTrackInfo,
                            onCheckedChange = onShowTrackInfo,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenActionButtons)
                            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("播放页操作按钮", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = actionButtonsSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "播放页操作按钮",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSleepTimer = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (sleepTimer.isActive) {
                                Icons.Rounded.FilledBedtime
                            } else {
                                Icons.Outlined.Bedtime
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("睡眠定时", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = sleepTimerSummary(sleepTimer),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (sleepTimer.isActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "打开睡眠定时",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showSleepTimer) {
        SleepTimerDialog(
            state = sleepTimer,
            onSelect = onSetSleepTimer,
            onSelectCustom = onSetSleepTimerCustom,
            onDismiss = { showSleepTimer = false },
        )
    }

    optionPicker?.let { picker ->
        OptionPickerDialog(
            title = picker.title,
            options = picker.options,
            selectedId = picker.selectedId,
            onSelect = picker.onSelect,
            onDismiss = { optionPicker = null },
        )
    }
}

/** 歌词设置：在线歌词开关、字号/间距、时间偏移与实时预览。 */
@Composable
fun LyricsSettingsScreen(
    settings: AppSettings,
    onOnlineLyrics: (Boolean) -> Unit,
    onLyricFontScale: (Float) -> Unit,
    onLyricSpacing: (Int) -> Unit,
    onLyricOffsetMs: (Int) -> Unit,
    onBack: () -> Unit,
) {
    SettingsSubScreen(title = "歌词设置", onBack = onBack) { modifier ->
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("歌词") }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOnlineLyrics(!settings.onlineLyrics) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notes,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("在线歌词", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "优先 QQ音乐，其次 LRCLIB；仅发送歌名/艺术家/时长",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.onlineLyrics,
                            onCheckedChange = onOnlineLyrics,
                        )
                    }
                }
            }

            item {
                SettingsGroup {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        SettingSlider(
                            title = "歌词字号",
                            valueLabel = String.format(Locale.US, "%.2f×", settings.lyricFontScale),
                            value = settings.lyricFontScale,
                            range = SettingsRepository.MIN_LYRIC_FONT_SCALE..
                                SettingsRepository.MAX_LYRIC_FONT_SCALE,
                            // 0.8~2.8 以 0.05 为一档（39 个中间档），默认 1.2 落在档位上。
                            steps = 39,
                            onChange = onLyricFontScale,
                        )
                        Spacer(Modifier.height(10.dp))
                        SettingSlider(
                            title = "上下间距",
                            valueLabel = "${settings.lyricSpacing} dp",
                            value = settings.lyricSpacing.toFloat(),
                            range = SettingsRepository.MIN_LYRIC_SPACING.toFloat()..
                                SettingsRepository.MAX_LYRIC_SPACING.toFloat(),
                            steps = 10,
                            onChange = { onLyricSpacing(it.roundToInt()) },
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("歌词时间偏移", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "正数 = 歌词延后，负数 = 歌词提前",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatLyricOffset(settings.lyricOffsetMs),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (settings.lyricOffsetMs == 0) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    onLyricOffsetMs(
                                        SettingsRepository.stepLyricOffsetMs(settings.lyricOffsetMs, -1)
                                    )
                                },
                                enabled = settings.lyricOffsetMs > SettingsRepository.MIN_LYRIC_OFFSET_MS,
                            ) { Text("−0.5s") }
                            TextButton(
                                onClick = {
                                    onLyricOffsetMs(
                                        SettingsRepository.stepLyricOffsetMs(settings.lyricOffsetMs, 1)
                                    )
                                },
                                enabled = settings.lyricOffsetMs < SettingsRepository.MAX_LYRIC_OFFSET_MS,
                            ) { Text("+0.5s") }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { onLyricOffsetMs(SettingsRepository.DEFAULT_LYRIC_OFFSET_MS) },
                                enabled = settings.lyricOffsetMs != SettingsRepository.DEFAULT_LYRIC_OFFSET_MS,
                            ) { Text("重置") }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    LyricPreview(
                        fontScale = settings.lyricFontScale,
                        spacingDp = settings.lyricSpacing,
                    )
                }
            }
        }
    }
}

/** 媒体库：在线封面 / 在线艺术家图片与补全、重新扫描、最短时长与排除文件夹。 */
@Composable
fun LibrarySettingsScreen(
    settings: AppSettings,
    songCount: Int,
    folders: List<String>,
    onOnlineArtwork: (Boolean) -> Unit,
    onOnlineArtistImages: (Boolean) -> Unit,
    onMinDurationMs: (Long) -> Unit,
    onExcludedDirs: (Set<String>) -> Unit,
    onRescan: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backfill by ArtworkBackfill.state.collectAsStateWithLifecycle()
    var showExcludedFolders by remember { mutableStateOf(false) }

    SettingsSubScreen(title = "媒体库", onBack = onBack) { modifier ->
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("封面") }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOnlineArtwork(!settings.onlineArtwork) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("在线专辑封面", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "缺少内嵌封面时，按专辑名/艺术家联网检索并缓存在本机",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.onlineArtwork,
                            onCheckedChange = onOnlineArtwork,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOnlineArtistImages(!settings.onlineArtistImages) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("在线艺术家图片", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "没有自定义图片时，按艺术家名从 QQ 音乐 / 网易云音乐检索并缓存在本机",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.onlineArtistImages,
                            onCheckedChange = onOnlineArtistImages,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = backfillSummary(backfill),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (backfill.running) {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { backfill.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (backfill.total > 0) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "已检查 ${backfill.processed}/${backfill.total}，新增 ${backfill.fetched} 张",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { ArtworkBackfill.cancel() }) { Text("停止") }
                        } else {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                // 手动补全是明确的用户意图：忽略负缓存重试一次，本地已有的封面仍会跳过
                                onClick = { ArtworkBackfill.start(scope, context, force = true) },
                                enabled = settings.onlineArtwork,
                            ) { Text("补全缺失封面") }
                        }
                    }
                }
            }

            item {
                SettingsGroup {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "已扫描到 $songCount 首本地歌曲",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRescan) { Text("重新扫描") }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("扫描设置", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "最短时长：忽略更短的音频，0 表示不按长度过滤",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatMinDuration(settings.minDurationMs),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    onMinDurationMs(
                                        SettingsRepository.stepMinDurationMs(settings.minDurationMs, -1)
                                    )
                                },
                                enabled = settings.minDurationMs > SettingsRepository.MIN_SCAN_DURATION_MS,
                            ) { Text("−5s") }
                            TextButton(
                                onClick = {
                                    onMinDurationMs(
                                        SettingsRepository.stepMinDurationMs(settings.minDurationMs, 1)
                                    )
                                },
                                enabled = settings.minDurationMs < SettingsRepository.MAX_SCAN_DURATION_MS,
                            ) { Text("+5s") }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { onMinDurationMs(SettingsRepository.DEFAULT_SCAN_DURATION_MS) },
                                enabled = settings.minDurationMs != SettingsRepository.DEFAULT_SCAN_DURATION_MS,
                            ) { Text("恢复默认") }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showExcludedFolders = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("排除的文件夹", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = excludedDirsSummary(settings.excludedDirs.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (settings.excludedDirs.isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "选择排除的文件夹",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showExcludedFolders) {
        ExcludedFoldersDialog(
            folders = folders,
            excluded = settings.excludedDirs,
            onConfirm = { selected ->
                onExcludedDirs(selected)
                showExcludedFolders = false
            },
            onDismiss = { showExcludedFolders = false },
        )
    }
}

private fun supportsDynamicColor(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** 播放速度的显示文案：整 0.1 档显示 1 位小数，其余显示 2 位。 */
internal fun formatPlaybackSpeed(speed: Float): String {
    val scaled = (speed * 100f).roundToInt()
    return if (scaled % 10 == 0) {
        String.format(Locale.US, "%.1f×", speed)
    } else {
        String.format(Locale.US, "%.2f×", speed)
    }
}

/** 半音的带符号显示：+2 / 0 / -3。 */
internal fun signedSemitones(semitones: Int): String =
    if (semitones > 0) "+$semitones" else semitones.toString()

private fun appIconLabel(id: String): String = when (id) {
    "purple" -> "紫色"
    "dark" -> "深色"
    "mono" -> "单色"
    else -> "浅蓝"
}

/** 主题模式的显示文案。 */
private fun themeModeLabel(mode: Int): String = when (mode) {
    SettingsRepository.THEME_LIGHT -> "浅色"
    SettingsRepository.THEME_DARK -> "深色"
    else -> "跟随系统"
}

/** 自定义主色的显示文案：0 表示跟随主题，未知色值退回十六进制。 */
private fun accentColorLabel(argb: Int): String = when {
    argb == 0 -> "跟随主题"
    else -> AppearanceOptions.accentColors.firstOrNull { it.argb == argb }?.label
        ?: String.format(Locale.US, "#%08X", argb)
}

/** 应用语言的显示文案；未匹配到时按跟随系统处理。 */
private fun languageLabel(tag: String): String =
    AppearanceOptions.languages.firstOrNull { it.tag == tag }?.label
        ?: AppearanceOptions.languages.first().label

/** 把歌词偏移格式化为带符号的秒：+0.5s / -0.5s / 0.0s。 */
private fun formatLyricOffset(offsetMs: Int): String {
    if (offsetMs == 0) return "0.0s"
    val sign = if (offsetMs > 0) "+" else "-"
    return String.format(Locale.US, "%s%.1fs", sign, kotlin.math.abs(offsetMs) / 1000f)
}

/** 把最短时长格式化为「15 秒 / 1 分 30 秒 / 5 分钟」，让用户一眼看出当前阈值。 */
private fun formatMinDuration(minDurationMs: Long): String {
    val totalSeconds = minDurationMs.coerceAtLeast(0L) / 1000L
    return when {
        totalSeconds < 60L -> "$totalSeconds 秒"
        totalSeconds % 60L == 0L -> "${totalSeconds / 60L} 分钟"
        else -> "${totalSeconds / 60L} 分 ${totalSeconds % 60L} 秒"
    }
}

/** 排除文件夹行的摘要文案：未排除 / 已排除 N 个。 */
private fun excludedDirsSummary(excludedCount: Int): String =
    if (excludedCount <= 0) "未排除" else "已排除 $excludedCount 个"

/**
 * 选择要排除的文件夹。
 *
 * 进入对话框时拍一份快照，勾选只改本地草稿：点「完成」才真正写回设置，
 * 取消 / 点空白 / 返回键都不会改动已保存的排除列表。
 * 列表用 [LazyColumn] + 高度上限，避免目录很多时把对话框撑出屏幕。
 */
@Composable
private fun ExcludedFoldersDialog(
    folders: List<String>,
    excluded: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    // 已排除但本次没扫描到的旧目录也要列出来，否则用户没法取消勾选它
    val entries = remember(folders, excluded) {
        (folders + excluded).distinct().sorted()
    }
    var draft by remember(excluded) { mutableStateOf(excluded) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("排除的文件夹") },
        text = {
            Column {
                Text(
                    text = if (entries.isEmpty()) {
                        "还没有扫描到任何文件夹。"
                    } else {
                        "勾选的文件夹（含子文件夹）里的歌曲不会出现在媒体库中。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (entries.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                    ) {
                        items(entries, key = { it }) { folder ->
                            val checked = folder in draft
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        draft = if (checked) draft - folder else draft + folder
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { next ->
                                        draft = if (next) draft + folder else draft - folder
                                    },
                                )
                                Text(
                                    text = folder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft) }) { Text("完成") }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { draft = emptySet() },
                    enabled = draft.isNotEmpty(),
                ) { Text("全部恢复") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
internal fun SettingsGroup(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

/** 设置首页的二级菜单入口行：图标 + 标题 + 当前值摘要 + 右箭头。 */
@Composable
private fun EntryRow(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
    summaryColor: Color? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = summaryColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "打开$title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChoiceRow(
    icon: ImageVector,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** 带开关的设置行：整行可点，右侧 Switch 同步切换。 */
@Composable
internal fun SwitchRow(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

/**
 * 打开单选弹窗的设置行：左侧标题，右侧当前选中项与箭头。
 *
 * [valueSwatch] 非空时在文案前显示一个色块，用于「自定义主色」。
 */
@Composable
private fun ValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
    valueSwatch: Color? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        if (valueSwatch != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(valueSwatch),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "打开$title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 通用单选弹窗的状态：长列表的选项、当前值与选中回调。 */
private data class OptionPickerState(
    val title: String,
    val options: List<AppearanceOption>,
    val selectedId: Int,
    val onSelect: (Int) -> Unit,
)

/**
 * 播放页主题 / 封面切换动效共用的单选弹窗。
 *
 * 列表高度上限 360dp，超出可滚动；点击任一项立即回调并关闭，不需要二次确认。
 */
@Composable
private fun OptionPickerDialog(
    title: String,
    options: List<AppearanceOption>,
    selectedId: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                items(options, key = { it.id }) { option ->
                    val selected = option.id == selectedId
                    val choose = {
                        onSelect(option.id)
                        onDismiss()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = choose)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = choose)
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/**
 * 自定义主色色板：首个「跟随主题」+ 12 个预设颜色。
 *
 * 色块直观展示颜色，选中的那一项同时用描边和单选圆点标记；点击立即回调并关闭。
 */
@Composable
private fun AccentColorDialog(
    selectedArgb: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义主色") },
        text = {
            Column {
                Text(
                    text = "选择应用的主色；「跟随主题」时不覆盖主题配色。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(AppearanceOptions.accentColors, key = { it.argb }) { option ->
                        val selected = option.argb == selectedArgb
                        val choose = {
                            onSelect(option.argb)
                            onDismiss()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = choose)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (option.argb == 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color(option.argb)
                                        }
                                    )
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = CircleShape,
                                    ),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold
                                else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f),
                            )
                            RadioButton(selected = selected, onClick = choose)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 应用语言选择弹窗：跟随系统 + 8 种语言，选中立即回调并关闭。 */
@Composable
private fun LanguagePickerDialog(
    selectedTag: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("应用语言") },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                items(AppearanceOptions.languages, key = { it.tag }) { option ->
                    val selected = option.tag == selectedTag
                    val choose = {
                        onSelect(option.tag)
                        onDismiss()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = choose)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = choose)
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 设置页里"补全缺失封面"的状态文案。 */
private fun backfillSummary(state: ArtworkBackfill.State): String = when {
    state.running -> "正在检查媒体库，只会给缺少封面的专辑联网检索…"
    state.finished && state.cancelled ->
        "已停止：新增 ${state.fetched} 张，无匹配 ${state.noMatch} 张，失败 ${state.failed} 张"
    state.finished ->
        "上次完成：检查 ${state.total} 张专辑，新增 ${state.fetched} 张，" +
            "无匹配 ${state.noMatch} 张，失败 ${state.failed} 张"
    else -> "只处理本地没有内嵌封面的专辑；已缓存的不会重复下载。"
}

/** 设置页里的滑块行：左侧标题，右侧当前值。 */
@Composable
internal fun SettingSlider(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
        )
    }
}

/** 字号 / 间距的实时预览：高亮行用播放控件主色，和歌词页保持一致。 */
@Composable
private fun LyricPreview(fontScale: Float, spacingDp: Int) {
    val base = MaterialTheme.typography.bodyLarge
    val baseFontSp = base.fontSize.value.takeIf { it.isFinite() && it > 0f } ?: LyricLayout.BASE_FONT_SP
    val mainFontSp = LyricLayout.mainFontSp(baseFontSp, fontScale)
    val style = base.copy(
        fontSize = mainFontSp.sp,
        lineHeight = LyricLayout.lineHeightSp(mainFontSp).sp,
        fontWeight = FontWeight.Bold,
    )
    Column(Modifier.padding(horizontal = LyricLayout.LIST_HORIZONTAL_DP.dp, vertical = 12.dp)) {
        Text(
            text = "跌倒了就不敢继续往前走",
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LyricLayout.ROW_HORIZONTAL_DP.dp, vertical = spacingDp.dp)
                .padding(bottom = LyricLayout.ROW_SEPARATION_DP.dp),
        )
        Text(
            text = "为什么人要这么的脆弱 堕落",
            style = style,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LyricLayout.ROW_HORIZONTAL_DP.dp, vertical = spacingDp.dp)
                .padding(bottom = LyricLayout.ROW_SEPARATION_DP.dp),
        )
    }
}
