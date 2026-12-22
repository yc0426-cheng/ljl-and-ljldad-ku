package com.yc.lzxapplication.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.yc.lzxapplication.service.BillAccessibilityService
import com.yc.lzxapplication.service.BillNotificationListenerService

private const val PERMISSION_LOG_TAG = "BillPermission"

/** 当前 App 是否已获得通知监听权限 */
fun isNotificationListenerEnabled(context: Context): Boolean {
    return NotificationManagerCompat
        .getEnabledListenerPackages(context)
        .contains(context.packageName)
}

/** 跳转到系统「通知使用权」设置页 */
fun openNotificationListenerSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
}

/** 在已授权的情况下请求系统重新绑定通知监听服务（解决覆盖安装后未自动重连问题） */
fun requestNotificationListenerRebind(context: Context) {
    if (!isNotificationListenerEnabled(context)) return
    try {
        NotificationListenerService.requestRebind(
            ComponentName(context, BillNotificationListenerService::class.java)
        )
    } catch (e: Exception) {
        Log.w(PERMISSION_LOG_TAG, "请求重绑通知监听服务失败", e)
    }
}

/** 当前 App 是否已开启无障碍自动记账服务 */
fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false

    val targetComponent = ComponentName(context, BillAccessibilityService::class.java)
    return enabledServices.split(':')
        .mapNotNull { ComponentName.unflattenFromString(it.trim()) }
        .any { it == targetComponent }
}

/** 跳转到系统「无障碍」设置页 */
fun openAccessibilitySettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
}