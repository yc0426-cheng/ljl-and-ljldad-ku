package com.yc.lzxapplication.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yc.lzxapplication.util.isAccessibilityServiceEnabled
import com.yc.lzxapplication.util.isNotificationListenerEnabled
import com.yc.lzxapplication.util.openAccessibilitySettings
import com.yc.lzxapplication.util.openNotificationListenerSettings

/**
 * 前置步骤状态：未开启 / 执行中 / 已开启 / 需手动处理
 */
enum class SetupStepState { OFF, RUNNING, ON, MANUAL }

/**
 * 初始化加载页：启动时检查前置条件期间的过渡界面
 */
@Composable
fun SetupLoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "正在初始化…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 进入主页前的初始化页：两项前置条件都开启后才允许进入主页
 */
@Composable
fun SetupScreen(onEnterHome: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notificationStep by remember {
        mutableStateOf(
            if (isNotificationListenerEnabled(context)) SetupStepState.ON else SetupStepState.OFF
        )
    }
    var accessibilityStep by remember {
        mutableStateOf(
            if (isAccessibilityServiceEnabled(context)) SetupStepState.ON else SetupStepState.OFF
        )
    }

    val refresh: () -> Unit = {
        notificationStep =
            if (isNotificationListenerEnabled(context)) SetupStepState.ON else SetupStepState.OFF
        accessibilityStep =
            if (isAccessibilityServiceEnabled(context)) SetupStepState.ON else SetupStepState.OFF
    }

    // 从系统设置页返回时自动重新检测
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val doneCount = listOf(notificationStep, accessibilityStep)
        .count { it == SetupStepState.ON }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 48.dp),
    ) {
        Text(
            text = "开始使用前",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "开启以下两项后，才能自动记录微信 / 支付宝账单",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(20.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(12.dp),
                )
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            SetupStepRow(
                index = 1,
                title = "通知使用权",
                description = "读取微信 / 支付宝支付通知",
                state = notificationStep,
                doneText = "已开启",
                actionText = "去开启",
                onAction = { openNotificationListenerSettings(context) },
            )
            SetupStepRow(
                index = 2,
                title = "无障碍服务",
                description = "识别红包、提现、扫码付款结果页",
                state = accessibilityStep,
                doneText = "已开启",
                actionText = "去开启",
                onAction = { openAccessibilitySettings(context) },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "在系统设置页找到「小李钱包自动记账」或「小李钱包无障碍记账」并打开开关，返回本页会自动刷新状态。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = "已完成 $doneCount/2 项",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onEnterHome,
            enabled = doneCount == 2,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (doneCount == 2) "进入主页" else "开启后自动解锁")
        }
    }
}

/**
 * 单个前置步骤行：左侧步骤说明，右侧显示状态或操作入口
 */
@Composable
internal fun SetupStepRow(
    index: Int,
    title: String,
    description: String,
    state: SetupStepState,
    doneText: String,
    actionText: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$index. $title",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        when (state) {
            SetupStepState.ON -> Text(
                text = doneText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
            )

            SetupStepState.RUNNING -> Text(
                text = "执行中…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SetupStepState.OFF, SetupStepState.MANUAL -> TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (state == SetupStepState.MANUAL) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                ),
            ) {
                Text(text = actionText, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}