package com.melody.player.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.melody.player.BuildConfig
import com.melody.player.R
import com.melody.player.data.AppSettings
import com.melody.player.data.SettingsRepository
import com.melody.player.data.UpdateChecker
import com.melody.player.data.UpdateInfo
import com.melody.player.ui.NoInsets
import com.melody.player.ui.components.SupportAuthorSheet
import com.melody.player.ui.i18n.Text
import kotlinx.coroutines.launch

private const val REPO_URL = "https://github.com/Sanye223/Melody-Player"
private const val ISSUES_URL = "$REPO_URL/issues"

/** 开源致谢条目：标题、说明与对应的 GitHub 仓库。 */
private data class AboutCredit(
    val title: String,
    val summary: String,
    val url: String,
)

private val THIRD_PARTY_CREDITS = listOf(
    AboutCredit(
        title = "RetroMusicPlayer",
        summary = "设计规范与交互参考（GPL-3.0）",
        url = "https://github.com/RetroMusicPlayer/RetroMusicPlayer",
    ),
    AboutCredit(
        title = "Halcyon",
        summary = "歌词动效参考（Apache-2.0）",
        url = "https://github.com/Kifranei/Halcyon",
    ),
    AboutCredit(
        title = "MeiloX",
        summary = "歌词来源与逐字歌词交互参考（GPL-3.0）",
        url = "https://github.com/MeiloX/MeiloX",
    ),
    AboutCredit(
        title = "accompanist-lyrics-ui",
        summary = "歌词渲染与逐字歌词交互参考（Apache-2.0）",
        url = "https://github.com/6xingyv/accompanist-lyrics-ui",
    ),
    AboutCredit(
        title = "jixunmoe-go/qrc",
        summary = "QRC 歌词解密算法参考（MIT）",
        url = "https://github.com/jixunmoe-go/qrc",
    ),
    AboutCredit(
        title = "Jetpack Compose",
        summary = "界面框架",
        url = "https://github.com/androidx/androidx",
    ),
    AboutCredit(
        title = "Media3",
        summary = "播放引擎",
        url = "https://github.com/androidx/media",
    ),
    AboutCredit(
        title = "Coil",
        summary = "封面图片加载（Apache-2.0）",
        url = "https://github.com/coil-kt/coil",
    ),
    AboutCredit(
        title = "AMLL Hub",
        summary = "AMLL 逐字歌词检索接口",
        url = "https://github.com/amll-dev/amll-hub",
    ),
    AboutCredit(
        title = "AMLL TTML DB",
        summary = "AMLL TTML 逐字歌词数据",
        url = "https://github.com/amll-dev/amll-ttml-db",
    ),
    AboutCredit(
        title = "LRCLIB",
        summary = "行级歌词搜索服务",
        url = "https://github.com/tranxuanthang/lrclib",
    ),
)

private enum class UpdateCheckUiState { IDLE, CHECKING, UP_TO_DATE, FAILED }

/** 独立「关于」页：应用信息、检查更新、开源许可、项目链接与隐私说明。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    settings: AppSettings,
    onAutoCheckUpdates: (Boolean) -> Unit,
    onOpenLicense: () -> Unit,
    onOpenChangelog: () -> Unit,
    onUpdateAvailable: (UpdateInfo) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checkState by remember { mutableStateOf(UpdateCheckUiState.IDLE) }
    var showSupport by remember { mutableStateOf(false) }

    val hasNewVersion = UpdateChecker.isNewerVersion(
        BuildConfig.VERSION_NAME,
        settings.latestKnownVersion,
    )
    val newVersionLabel = "v${settings.latestKnownVersion}"

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun runUpdateCheck() {
        if (checkState == UpdateCheckUiState.CHECKING) return
        checkState = UpdateCheckUiState.CHECKING
        scope.launch {
            val now = System.currentTimeMillis()
            val info = UpdateChecker.fetchLatestRelease().getOrNull()
            if (info != null) {
                SettingsRepository.recordUpdateCheck(
                    context = context,
                    checkedAtMs = now,
                    latestVersion = info.latestVersion,
                    releaseUrl = info.releaseUrl,
                )
                checkState = if (
                    UpdateChecker.isNewerVersion(BuildConfig.VERSION_NAME, info.latestVersion)
                ) {
                    onUpdateAvailable(info)
                    UpdateCheckUiState.IDLE
                } else {
                    UpdateCheckUiState.UP_TO_DATE
                }
            } else {
                SettingsRepository.recordUpdateCheck(context, now)
                checkState = UpdateCheckUiState.FAILED
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = NoInsets,
            topBar = {
                TopAppBar(
                    title = { Text("关于") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(colorResource(R.color.ic_launcher_background)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = "Melody Player",
                                modifier = Modifier.size(72.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Melody Player",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                    Text(
                        text = "本地音乐播放器 · 封面取色 · 仅在线歌词、封面与艺术家图片按需联网，不上传音频文件。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openUrl(REPO_URL) }
                            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("作者：Sanye223", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Copyright © 2026 Sanye223",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "以 GPL-3.0 开源",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "打开 GitHub 仓库",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                SectionTitle("检查更新")

                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = checkState != UpdateCheckUiState.CHECKING) {
                                runUpdateCheck()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("检查更新", style = MaterialTheme.typography.titleSmall)
                            when {
                                checkState == UpdateCheckUiState.CHECKING -> Text(
                                    text = "检查更新中…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                checkState == UpdateCheckUiState.FAILED -> Text(
                                    text = "检查更新失败，请检查网络后重试",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )

                                hasNewVersion -> Text(
                                    text = "发现新版本 $newVersionLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )

                                checkState == UpdateCheckUiState.UP_TO_DATE -> Text(
                                    text = "已是最新版本",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (checkState == UpdateCheckUiState.CHECKING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "检查更新",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SwitchRow(
                        icon = Icons.Rounded.Refresh,
                        title = "自动检查更新",
                        summary = "启动时每天最多检查一次；关闭后启动不会自动联网检查",
                        checked = settings.autoCheckUpdates,
                        onCheckedChange = onAutoCheckUpdates,
                    )
                }

                SectionTitle("项目链接")

                SettingsGroup {
                    AboutActionRow(
                        icon = Icons.Rounded.Code,
                        title = "GitHub 仓库",
                        onClick = { openUrl(REPO_URL) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    AboutActionRow(
                        icon = Icons.Rounded.History,
                        title = "更新日志",
                        onClick = onOpenChangelog,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    AboutActionRow(
                        icon = Icons.Rounded.BugReport,
                        title = "问题反馈",
                        onClick = { openUrl(ISSUES_URL) },
                    )
                }

                SectionTitle("赞赏")

                SettingsGroup {
                    AboutActionRow(
                        icon = Icons.Rounded.Favorite,
                        title = "赞赏作者",
                        summary = "如果 Melody Player 对你有帮助，可以请作者喝杯咖啡",
                        onClick = { showSupport = true },
                    )
                }

                SectionTitle("隐私说明")

                SettingsGroup {
                Text(
                    text = "所有数据都保存在本机，不需要账号。除按需开启的在线歌词、在线封面与在线艺术家图片，以及你主动触发的检查更新外，不会发送任何网络请求；不会上传音频文件或设备信息。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }

                SectionTitle("开源许可")

                SettingsGroup {
                    AboutActionRow(
                        icon = Icons.Rounded.Description,
                        title = "查看许可证",
                        onClick = onOpenLicense,
                    )
                }

                SectionTitle("开源致谢")

                SettingsGroup {
                    THIRD_PARTY_CREDITS.forEachIndexed { index, credit ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                        CreditRow(
                            title = credit.title,
                            summary = credit.summary,
                            onClick = { openUrl(credit.url) },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
        if (showSupport) {
            SupportAuthorSheet(onDismiss = { showSupport = false })
        }
    }
}

@Composable
private fun AboutActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    summary: String? = null,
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
        if (summary != null) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "打开$title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 开源致谢条目：整行可点击，跳转到对应项目的 GitHub 仓库。 */
@Composable
private fun CreditRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "打开 GitHub 仓库",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
