package com.melody.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.melody.player.data.ReleaseNoteBlock
import com.melody.player.data.ReleaseNotesParser
import com.melody.player.ui.i18n.Text
import kotlin.math.roundToInt

/** 更新弹层默认露出的屏高比例（50%），与更新日志弹层一致。 */
private const val UPDATE_SHEET_COLLAPSED_HEIGHT_FRACTION = 0.50f

/** Material 3 `BottomSheetDefaults.DragHandle()` 的总高度：4dp 手柄 + 上下各 22dp 内边距。 */
private val DragHandleHeight = 48.dp

/**
 * 检查更新发现新版本时弹出的更新内容弹层，外观与手势复用更新日志的 [Md3BottomSheet]：
 * 默认露出约 50% 屏高，上滑可展开至状态栏下沿，下滑 / 遮罩 / 返回键关闭；
 * 标题与底部「前往下载」按钮固定，中间是滚动的最新版本更新内容。
 *
 * [Md3BottomSheet] 的内容层始终有整屏高度、靠平移露出不同高度；因此这里按弹层当前
 * 可见高度给内容定高，底部按钮才会在折叠态也贴在屏幕底部，而不是落在屏幕外。
 */
@Composable
fun UpdateAvailableBottomSheet(
    version: String,
    releaseNotes: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
) {
    val newVersionLabel = "v$version"
    val blocks = remember(releaseNotes) { ReleaseNotesParser.parse(releaseNotes) }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat().coerceAtLeast(0f)
    val navBarBottom = with(density) { navBarBottomPx.toDp() }
    val dragHandleHeightPx = with(density) { DragHandleHeight.toPx() }
    Md3BottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.zIndex(21f),
        sheetTitle = "发现新版本 $newVersionLabel",
        collapsedTop = { fullHeightPx, _ ->
            fullHeightPx * (1f - UPDATE_SHEET_COLLAPSED_HEIGHT_FRACTION)
        },
    ) { scope ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val fullHeightPx = scope.fullHeightPx
                    val offsetPx = scope.offset
                        .takeIf { it.isFinite() }
                        ?: scope.collapsedOffsetPx
                    val visibleHeightPx = if (fullHeightPx <= 0f) {
                        constraints.maxHeight
                    } else {
                        (fullHeightPx - offsetPx - dragHandleHeightPx)
                            .roundToInt()
                            .coerceIn(0, constraints.maxHeight)
                    }
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = visibleHeightPx, maxHeight = visibleHeightPx),
                    )
                    layout(constraints.maxWidth, visibleHeightPx) {
                        placeable.place(0, 0)
                    }
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "发现新版本 $newVersionLabel",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }
            if (blocks.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp),
                ) {
                    Text(
                        text = "更新内容暂时无法获取，可前往 GitHub 查看完整说明并下载。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    blocks.forEach { block -> UpdateNoteBlock(block) }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Button(
                onClick = onDownload,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = 12.dp,
                        bottom = 16.dp + navBarBottom,
                    ),
            ) {
                Text("前往下载")
            }
        }
    }
}

@Composable
private fun UpdateNoteBlock(block: ReleaseNoteBlock) {
    when (block) {
        is ReleaseNoteBlock.Heading -> Text(
            text = block.text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        is ReleaseNoteBlock.Bullet -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "•",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                lineHeight = 18.sp,
            )
            Text(
                text = block.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f),
            )
        }

        is ReleaseNoteBlock.Paragraph -> Text(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 20.sp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
