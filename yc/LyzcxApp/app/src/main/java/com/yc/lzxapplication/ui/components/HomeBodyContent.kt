package com.yc.lzxapplication.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yc.lzxapplication.data.entity.EntryType
import com.yc.lzxapplication.data.entity.Orders
import java.util.Calendar
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 支出分类（金额单位为元）
 */
private data class ExpenseCategory(
    val name: String,
    val amount: Float,
    val color: Color,
)

private val CATEGORY_PALETTE = listOf(
    Color(0xFFE57373),
    Color(0xFF64B5F6),
    Color(0xFFFFB74D),
    Color(0xFF81C784),
    Color(0xFFBA68C8),
    Color(0xFF90A4AE),
)

private data class MonthlyOverviewStats(
    val income: Float,
    val total: Float,
    val remaining: Float,
    val monthOnMonth: Float,
    val categories: List<ExpenseCategory>,
)

@Composable
fun HomeBodyContent(
    orders: List<Orders>,
    modifier: Modifier = Modifier,
) {
    val stats = remember(orders) { computeMonthlyStats(orders) }
    val categories = stats.categories
    val total = stats.total
    val income = stats.income
    val remaining = stats.remaining
    val monthOnMonth = stats.monthOnMonth

    // 当前选中的分类下标，-1 表示未选中
    var selectedIndex by remember { mutableIntStateOf(-1) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
        ) {
            Text(
                text = "本月概览",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 左侧：单独的一列收支统计
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatBlock(
                        label = "收入",
                        value = formatMoney(income),
                    )
                    StatBlock(
                        label = "剩余金额",
                        value = formatMoney(remaining),
                        valueColor = MaterialTheme.colorScheme.primary,
                    )
                    StatBlock(
                        label = "支出",
                        value = formatMoney(total),
                    )
                    StatBlock(
                        label = "较上月",
                        value = String.format(Locale.CHINA, "%+.1f%%", monthOnMonth),
                        // 支出上涨用红色警示，下降用绿色
                        valueColor = if (monthOnMonth > 0) Color(0xFFE53935) else Color(0xFF43A047),
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                // 右侧：支出分类饼图
                PieChart(
                    categories = categories,
                    total = total,
                    selectedIndex = selectedIndex,
                    onSelect = { selectedIndex = it },
                    modifier = Modifier.size(140.dp),
                )
            }
        }
    }
}

@Composable
private fun StatBlock(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
        )
    }
}

/**
 * 环形图：中心显示总支出，各分类按金额占比绘制
 * 入场时扇形从 0 展开；按住某段后该段向外突出、其余变暗，滑动可跟随切换
 */
@Composable
private fun PieChart(
    categories: List<ExpenseCategory>,
    total: Float,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val holeColor = MaterialTheme.colorScheme.surface

    var animationStarted by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(
        targetValue = if (animationStarted) 1f else 0f,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "pieSweep",
    )
    LaunchedEffect(Unit) {
        animationStarted = true
    }

    Box(
        modifier = modifier.pointerInput(categories, total) {
            // 根据触点位置算出落在哪个扇形上，-1 表示不在任何扇形内
            fun segmentAt(position: Offset): Int {
                if (total <= 0f) return -1

                val center = Offset(size.width / 2f, size.height / 2f)
                val minSide = minOf(size.width, size.height).toFloat()
                val dx = position.x - center.x
                val dy = position.y - center.y
                val distance = hypot(dx, dy)
                // 中心挖空区域或圆外不算命中
                if (distance < minSide / 4f || distance > minSide / 2f) return -1

                // 屏幕角度（0° 指向右侧、顺时针增大）换算成从 12 点方向起的角度
                val screenAngle = (Math.toDegrees(atan2(dy, dx).toDouble()) + 360.0) % 360.0
                val angleFromStart = (screenAngle + 90.0) % 360.0

                var accumulated = 0f
                for ((index, category) in categories.withIndex()) {
                    val sweep = category.amount / total * 360f
                    if (angleFromStart >= accumulated && angleFromStart < accumulated + sweep) {
                        return index
                    }
                    accumulated += sweep
                }
                return -1
            }

            // 按住即选中，手指在饼图上滑动时自动切换到当前悬停的扇形
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                onSelect(segmentAt(down.position))

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    onSelect(segmentAt(change.position))
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (total <= 0f) {
                drawArc(
                    color = Color(0xFFE0E0E0),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                )
                drawCircle(color = holeColor, radius = size.minDimension / 4f)
                return@Canvas
            }

            val popOffset = size.minDimension * 0.06f
            var startAngle = -90f

            categories.forEachIndexed { index, category ->
                val sweepAngle = category.amount / total * 360f * progress
                val isSelected = index == selectedIndex
                val arcColor = when {
                    selectedIndex == -1 -> category.color
                    isSelected -> category.color
                    else -> category.color.copy(alpha = 0.35f)
                }

                if (sweepAngle > 0f) {
                    // 选中段沿角平分线方向外移，做出"突出"效果
                    val midRadians = Math.toRadians((startAngle + sweepAngle / 2f).toDouble())
                    val offsetX = if (isSelected) (cos(midRadians) * popOffset).toFloat() else 0f
                    val offsetY = if (isSelected) (sin(midRadians) * popOffset).toFloat() else 0f

                    drawArc(
                        color = arcColor,
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = true,
                        topLeft = Offset(offsetX, offsetY),
                    )
                }
                startAngle += sweepAngle
            }

            // 中心挖空，形成环形图
            drawCircle(color = holeColor, radius = size.minDimension / 4f)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (selectedIndex in categories.indices) categories[selectedIndex].name else "总支出",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatMoney(
                    if (selectedIndex in categories.indices) categories[selectedIndex].amount else total
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun computeMonthlyStats(orders: List<Orders>): MonthlyOverviewStats {
    val calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val thisMonthStart = calendar.timeInMillis
    val nextMonthStart = (calendar.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
    val lastMonthStart = (calendar.clone() as Calendar).apply { add(Calendar.MONTH, -1) }.timeInMillis

    var income = 0.0
    var totalExpense = 0.0
    var lastMonthExpense = 0.0
    val expenseByCategory = linkedMapOf<String, Double>()

    for (order in orders) {
        when (order.timestamp) {
            in thisMonthStart until nextMonthStart -> {
                if (order.type == EntryType.INCOME) {
                    income += order.amount
                } else {
                    totalExpense += order.amount
                    val key = order.name.ifBlank { "其他" }
                    expenseByCategory[key] = (expenseByCategory[key] ?: 0.0) + order.amount
                }
            }
            in lastMonthStart until thisMonthStart -> {
                if (order.type == EntryType.EXPENSE) {
                    lastMonthExpense += order.amount
                }
            }
        }
    }

    val sorted = expenseByCategory.entries.sortedByDescending { it.value }
    val categories = if (sorted.size <= 5) {
        sorted.mapIndexed { index, entry ->
            ExpenseCategory(
                name = entry.key,
                amount = entry.value.toFloat(),
                color = CATEGORY_PALETTE[index % CATEGORY_PALETTE.size],
            )
        }
    } else {
        val topFive = sorted.take(5).mapIndexed { index, entry ->
            ExpenseCategory(
                name = entry.key,
                amount = entry.value.toFloat(),
                color = CATEGORY_PALETTE[index],
            )
        }
        val otherSum = sorted.drop(5).sumOf { it.value }.toFloat()
        topFive + ExpenseCategory(name = "其他", amount = otherSum, color = CATEGORY_PALETTE[5])
    }

    val totalFloat = totalExpense.toFloat()
    val incomeFloat = income.toFloat()
    val lastMonthFloat = lastMonthExpense.toFloat()
    val monthOnMonth = if (lastMonthFloat == 0f) 0f else (totalFloat - lastMonthFloat) / lastMonthFloat * 100f

    return MonthlyOverviewStats(
        income = incomeFloat,
        total = totalFloat,
        remaining = incomeFloat - totalFloat,
        monthOnMonth = monthOnMonth,
        categories = categories,
    )
}

private fun formatMoney(amount: Float): String =
    "¥" + String.format(Locale.CHINA, "%,.2f", amount)