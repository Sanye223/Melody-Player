package com.melody.player.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset
import com.melody.player.ui.i18n.Text

/** 二级菜单里的一个单选条目（例如网格大小的 1~8、网格样式的 6 种）。 */
data class MetroMenuChoice(
    val label: String,
    val selected: Boolean,
    val onSelect: () -> Unit,
)

/**
 * 列表页右上角 Metro 风格菜单的一行：
 * - [SubMenu]：点开后在本菜单内切换到选项列表，右侧带 `>`；
 * - [Check]：带复选框，点一下切换并关闭；
 * - [Action]：普通动作（例如「设置」「新建歌单」），点击即关闭并执行。
 */
sealed interface MetroMenuItem {
    data class SubMenu(val title: String, val choices: List<MetroMenuChoice>) : MetroMenuItem
    data class Check(
        val title: String,
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
    ) : MetroMenuItem

    data class Action(val title: String, val onClick: () -> Unit) : MetroMenuItem
}

/**
 * 对齐 RetroMusicPlayer / Metro 列表页的三点菜单：网格大小、网格样式、排序、
 * 可选的复选框项、设置。整体是一个大圆角悬浮面板；点开带 `>` 的条目后，
 * 面板切换成与 Metro 二级菜单一致的样式：顶部是分类标题，选项在右侧带单选圆圈，
 * 选中项打勾。再点选项即生效并收起菜单。
 *
 * 所有中文标题都走 [Text] 包装，切换应用语言后会跟随翻译。
 */
@Composable
fun MetroOptionsMenuButton(
    items: List<MetroMenuItem>,
    modifier: Modifier = Modifier,
    contentDescription: String = "更多操作",
) {
    var expanded by remember { mutableStateOf(false) }
    var openSubmenu by remember { mutableStateOf<Int?>(null) }
    val submenuIndex = openSubmenu?.takeIf { index ->
        index in items.indices && items[index] is MetroMenuItem.SubMenu
    }

    Box(modifier) {
        IconButton(
            onClick = {
                openSubmenu = null
                expanded = true
            },
        ) {
            Icon(Icons.Rounded.MoreVert, contentDescription = contentDescription)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                openSubmenu = null
            },
            modifier = Modifier.widthIn(min = 220.dp, max = 320.dp),
            offset = DpOffset(x = (-8).dp, y = 0.dp),
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 10.dp,
        ) {
            val sub = submenuIndex
            if (sub != null) {
                val item = items[sub] as MetroMenuItem.SubMenu
                // Metro 风格二级菜单：分类标题在最上方（不带返回箭头），选项右侧是单选圆圈。
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                )
                item.choices.forEach { choice ->
                    DropdownMenuItem(
                        text = { Text(choice.label) },
                        trailingIcon = {
                            RadioButton(
                                selected = choice.selected,
                                onClick = null,
                            )
                        },
                        onClick = {
                            choice.onSelect()
                            openSubmenu = null
                            expanded = false
                        },
                    )
                }
            } else {
                items.forEachIndexed { index, item ->
                    when (item) {
                        is MetroMenuItem.SubMenu -> DropdownMenuItem(
                            text = { Text(item.title) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                )
                            },
                            onClick = { openSubmenu = index },
                        )

                        is MetroMenuItem.Check -> DropdownMenuItem(
                            text = { Text(item.title) },
                            trailingIcon = {
                                Checkbox(
                                    checked = item.checked,
                                    onCheckedChange = null,
                                )
                            },
                            onClick = {
                                item.onCheckedChange(!item.checked)
                                openSubmenu = null
                                expanded = false
                            },
                        )

                        is MetroMenuItem.Action -> DropdownMenuItem(
                            text = { Text(item.title) },
                            onClick = {
                                openSubmenu = null
                                expanded = false
                                item.onClick()
                            },
                        )
                    }
                }
            }
        }
    }
}
