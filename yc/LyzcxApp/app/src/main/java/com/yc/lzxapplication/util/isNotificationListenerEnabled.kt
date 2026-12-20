package com.yc.lzxapplication.util

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.yc.lzxapplication.service.BillAccessibilityService
import com.yc.lzxapplication.service.BillNotificationListenerService

private const val PERMISSION_LOG_TAG = "BillPermission"

/** Settings.Secure 中的通知使用权键（SDK 未公开，用字符串常量） */
private const val ENABLED_NOTIFICATION_LISTENERS_KEY = "enabled_notification_listeners"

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

/** 是否已通过 adb 授予写入安全设置的权限 */
fun canWriteSecureSettings(context: Context): Boolean {
    return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
        PackageManager.PERMISSION_GRANTED
}

/**
 * 尝试自动授予通知使用权：仅在缺失时写入并请求重绑。
 * 系统是否真正绑定需通过服务连接状态确认。
 * @return 是否发生了写入
 */
fun tryEnableNotificationListener(context: Context): Boolean {
    if (!canWriteSecureSettings(context)) return false

    val resolver = context.contentResolver
    val target = ComponentName(context, BillNotificationListenerService::class.java)
    val current = Settings.Secure.getString(
        resolver,
        ENABLED_NOTIFICATION_LISTENERS_KEY
    ).orEmpty()
    val enabledComponents = current.split(':')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val alreadyEnabled = enabledComponents.any {
        ComponentName.unflattenFromString(it)?.packageName == context.packageName
    }
    if (alreadyEnabled) {
        requestNotificationListenerRebind(context)
        return false
    }

    Settings.Secure.putString(
        resolver,
        ENABLED_NOTIFICATION_LISTENERS_KEY,
        (enabledComponents + target.flattenToString()).joinToString(":")
    )
    requestNotificationListenerRebind(context)
    Log.i(PERMISSION_LOG_TAG, "已尝试自动授予通知使用权")
    return true
}

/**
 * 检测无障碍服务是否被系统关闭，关闭时重新写回设置。
 * 仅在确实缺失时写入，避免频繁改写触发系统反复重绑服务。
 * @return 是否发生了写入恢复
 */
fun ensureAccessibilityServiceEnabled(context: Context): Boolean {
    if (!canWriteSecureSettings(context)) return false

    val resolver = context.contentResolver
    val target = ComponentName(context, BillAccessibilityService::class.java)
    val current = Settings.Secure.getString(
        resolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ).orEmpty()
    val enabledComponents = current.split(':')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    var restored = false
    if (enabledComponents.none { ComponentName.unflattenFromString(it) == target }) {
        val updated = (enabledComponents + target.flattenToString()).joinToString(":")
        Settings.Secure.putString(
            resolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            updated
        )
        restored = true
    }

    if (Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) {
        Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        restored = true
    }

    if (restored) {
        Log.i(PERMISSION_LOG_TAG, "无障碍服务已被系统关闭，已自动写回设置")
    }
    return restored
}