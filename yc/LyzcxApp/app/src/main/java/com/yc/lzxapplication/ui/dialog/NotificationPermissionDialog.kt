package com.yc.lzxapplication.ui.dialog

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.yc.lzxapplication.util.openNotificationListenerSettings

@Composable
fun NotificationPermissionDialog(
    onDismiss: () -> Unit,
    onGoSettings: () -> Unit = {
        // 默认实现：直接跳系统设置
        // 实际调用时可在外层注入，便于测试
    }
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("开启通知读取权限") },
        text = {
            Text(
                "为了自动记录微信 / 支付宝的收支账单，需要开启「通知使用权」。\n" +
                        "开启后，App 只会读取微信和支付宝的支付通知，不会读取其他内容。"
            )
        },
        confirmButton = {
            TextButton(onClick = {
                openNotificationListenerSettings(context)
                onGoSettings()
            }) {
                Text("去开启")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("暂不")
            }
        }
    )
}