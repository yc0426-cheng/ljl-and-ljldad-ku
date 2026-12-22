package com.yc.lzxapplication.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yc.lzxapplication.data.database.AppDatabase
import com.yc.lzxapplication.data.entity.EntryType
import com.yc.lzxapplication.data.entity.Orders
import com.yc.lzxapplication.data.entity.PayChannel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeEntriesContent(
    modifier: Modifier = Modifier,
    appDatabase: AppDatabase
) {

    // 列表数据
    val orders by remember(appDatabase) {
        appDatabase.orderDao().observeAll()
    }.collectAsState(initial = emptyList())

    val listState = rememberLazyListState()

    // 筛选条件：0 表示"全部"，其余下标对应枚举顺序
    val channelOptions = remember { listOf("全部") + PayChannel.entries.map { it.label } }
    val typeOptions = remember { listOf("全部") + EntryType.entries.map { it.label } }
    var channelIndex by remember { mutableIntStateOf(0) }
    var typeIndex by remember { mutableIntStateOf(0) }

    val visibleEntries = orders.filter { item ->
        (channelIndex == 0 || item.channel == PayChannel.entries.toTypedArray()[channelIndex - 1]) &&
                (typeIndex == 0 || item.type == EntryType.entries.toTypedArray()[typeIndex - 1])
    }

    // 概览和明细放在同一个 LazyColumn 里滚动，避免嵌套滚动
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item(key = "overview") {
            HomeBodyContent(orders = orders)
        }

        item(key = "title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "收支明细",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )

                // 按支付方式筛选
                FilterDropdown(
                    options = channelOptions,
                    selectedIndex = channelIndex,
                    onSelect = { channelIndex = it },
                )

                Spacer(modifier = Modifier.width(8.dp))

                // 按收入/支出筛选
                FilterDropdown(
                    options = typeOptions,
                    selectedIndex = typeIndex,
                    onSelect = { typeIndex = it },
                )
            }
        }

        items(
            items = visibleEntries,
            key = { it.id }
        ) { item ->
            EntryRow(item = item)
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }

        if (visibleEntries.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = if (orders.isEmpty()) "暂无收支记录" else "没有符合筛选的记录",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            // 列表末尾的兜底提示
            item(key = "footer") {
                Text(
                    text = "暂无更多记录",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * 筛选下拉框：始终显示当前选中项（默认"全部"），选中非"全部"时高亮
 */
@Composable
private fun FilterDropdown(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val isFiltering = selectedIndex > 0
    val contentColor = if (isFiltering) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant

    Box {
        Row(
            modifier = Modifier
                .border(
                    width = 1.dp,
                    color = if (isFiltering) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(8.dp),
                )
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = options[selectedIndex],
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
            )

            Spacer(modifier = Modifier.width(4.dp))

            // 下拉指示三角
            Canvas(modifier = Modifier.size(8.dp)) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width / 2f, size.height)
                    close()
                }
                drawPath(path = path, color = contentColor)
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            color = if (index == selectedIndex) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    onClick = {
                        onSelect(index)
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * 单条收支记录：渠道图标 + 类别 + 渠道/类型说明 + 金额
 */
@Composable
internal fun EntryRow(item: Orders) {
    val isIncome = item.type == EntryType.INCOME

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    if (isIncome) Color(0xFFE8F5E9) else Color(0xFFE3F2FD)
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(item.channel.iconRes),
                contentDescription = item.channel.label,
                modifier = Modifier.size(20.dp),
                tint = Color.Unspecified, // 保留渠道图标原色
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
            )
            val timeText = remember(item.timestamp) {
                SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(item.timestamp))
            }
            Text(
                text = "${item.channel.label} · ${item.type.label} · $timeText",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = (if (isIncome) "+" else "-") +
                    String.format(Locale.CHINA, "%,.2f", item.amount),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (isIncome) Color(0xFF43A047) else Color(0xFFE53935),
        )
    }
}