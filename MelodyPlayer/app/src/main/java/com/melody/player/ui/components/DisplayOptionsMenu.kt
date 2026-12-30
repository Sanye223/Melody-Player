package com.melody.player.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melody.player.ui.i18n.Text
import com.melody.player.ui.theme.AppearanceOption

/** 页面右上角「更多」菜单里的一个选项分组。 */
data class DisplayMenuSection(
    val title: String,
    val options: List<AppearanceOption>,
    val selectedId: Int,
    val onSelect: (Int) -> Unit,
)

/**
 * 列表 / 首页右上角的三点菜单：点开后按分组显示带复选框的显示选项。
 *
 * 单击选项立即生效并收起菜单；当前值打勾。这里只做单选（互斥）语义，
 * 使用 Checkbox 是为了让“当前选中哪一项”一眼可见。
 */
@Composable
fun DisplayOptionsMenuButton(
    sections: List<DisplayMenuSection>,
    modifier: Modifier = Modifier,
    contentDescription: String = "更多操作",
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = contentDescription)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            sections.forEachIndexed { index, section ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
                )
                section.options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        trailingIcon = {
                            Checkbox(checked = option.id == section.selectedId, onCheckedChange = null)
                        },
                        onClick = {
                            expanded = false
                            section.onSelect(option.id)
                        },
                    )
                }
            }
        }
    }
}
