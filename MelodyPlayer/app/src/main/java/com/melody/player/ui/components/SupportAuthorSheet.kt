package com.melody.player.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.melody.player.R
import com.melody.player.ui.i18n.AppLanguage
import com.melody.player.ui.i18n.Text
import kotlin.math.roundToInt

/** 赞赏方式：支付方式名称、对应二维码海报资源与无障碍描述。 */
private enum class TipMethod(
    val label: String,
    val imageRes: Int,
    val contentDescription: String,
) {
    ALIPAY("支付宝", R.drawable.tip_alipay, "支付宝赞赏码"),
    WECHAT("微信支付", R.drawable.tip_wechat, "微信支付赞赏码"),
}

/** 赞赏弹层默认露出约 78% 屏高，让长条二维码海报完整可扫；上滑可展开到状态栏下沿。 */
private const val SUPPORT_SHEET_COLLAPSED_HEIGHT_FRACTION = 0.78f

/** Material 3 `BottomSheetDefaults.DragHandle()` 的总高度：4dp 手柄 + 上下各 22dp 内边距。 */
private val SupportDragHandleHeight = 48.dp

/**
 * 关于页「赞赏作者」弹层：复用 [Md3BottomSheet]（同更新日志 / 更新内容弹层），
 * 在两个支付方式之间切换，展示对应的收款二维码海报。
 *
 * 完全离线展示，不发起任何网络请求、不记录点击；赞赏自愿、不影响任何功能。
 */
@Composable
fun SupportAuthorSheet(onDismiss: () -> Unit) {
    var method by remember { mutableStateOf(TipMethod.ALIPAY) }
    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat().coerceAtLeast(0f)
    val navBarBottom = with(density) { navBarBottomPx.toDp() }
    val dragHandleHeightPx = with(density) { SupportDragHandleHeight.toPx() }

    Md3BottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.zIndex(21f),
        sheetTitle = "赞赏作者",
        collapsedTop = { fullHeightPx, _ ->
            fullHeightPx * (1f - SUPPORT_SHEET_COLLAPSED_HEIGHT_FRACTION)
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
                }
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp + navBarBottom),
        ) {
            Text(
                text = "赞赏作者",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "赞赏完全自愿，不影响任何功能。感谢你的支持！",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TipMethod.entries.forEach { item ->
                    TipChip(
                        text = item.label,
                        selected = item == method,
                        onClick = { method = item },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(method.imageRes),
                    contentDescription = AppLanguage.translate(method.contentDescription),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "打开支付宝或微信扫一扫",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 支付方式胶囊：与播放速度预设同款外观，单行不折行，等宽平分。 */
@Composable
private fun TipChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = FilterChipDefaults.shape
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = FilterChipDefaults.Height)
            .clip(shape)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .border(
                border = FilterChipDefaults.filterChipBorder(enabled = true, selected = selected),
                shape = shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}
