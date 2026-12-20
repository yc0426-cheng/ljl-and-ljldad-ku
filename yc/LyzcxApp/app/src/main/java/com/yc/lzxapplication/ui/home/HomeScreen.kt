package com.yc.lzxapplication.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yc.lzxapplication.data.database.AppDatabase
import com.yc.lzxapplication.route.Route
import com.yc.lzxapplication.ui.components.HomeBottomBar
import com.yc.lzxapplication.ui.components.HomeEntriesContent
import com.yc.lzxapplication.ui.components.HomeTopBar
import com.yc.lzxapplication.ui.dialog.NotificationPermissionDialog
import com.yc.lzxapplication.ui.menu.MenuScreen
import com.yc.lzxapplication.util.isNotificationListenerEnabled
import com.yc.lzxapplication.util.requestNotificationListenerRebind

@Composable
fun HomeScreen(
    currentView: String,
    openSearchView: () -> Unit,
    openNotificationView: () -> Unit,
    openHomeView: () -> Unit,
    openMenuView: () -> Unit,
    openUserView: () -> Unit,
    openSettingView: () -> Unit
) {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // 单例数据库
    val appDatabase = remember { AppDatabase.getInstance(context) }

    // 是否显示权限弹窗
    var showPermissionDialog by remember {
        mutableStateOf(!isNotificationListenerEnabled(context))
    }

    // 从系统设置返回时重新检测，并在已授权时请求重绑以应对覆盖安装后的断连
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val enabled = isNotificationListenerEnabled(context)
                // 已授权 → 关闭弹窗并主动重绑服务；未授权且之前弹过 → 保持弹窗状态不变（不反复弹）
                if (enabled) {
                    showPermissionDialog = false
                    requestNotificationListenerRebind(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showPermissionDialog) {
        NotificationPermissionDialog(
            onDismiss = { showPermissionDialog = false },
            onGoSettings = { showPermissionDialog = false } // 可选：如果希望返回未授权时继续显示弹窗，可留空 {}
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 除底栏外的区域随 currentView 整体切换
        Box(modifier = Modifier.weight(1f)) {
            when (currentView) {
                Route.HOME -> HomeContent(
                    appDatabase = appDatabase,
                    openSearchView = openSearchView,
                    openNotificationView = openNotificationView
                )

                Route.MENU -> MenuScreen(
                    openUserView = openUserView,
                    openSettingView = openSettingView
                )
            }
        }

        // 底栏常驻，不随页面切换
        HomeBottomBar(
            currentView = currentView,
            onHomeClick = openHomeView,
            onMenuClick = openMenuView
        )
    }

    if (showPermissionDialog) {
        NotificationPermissionDialog(
            onDismiss = { showPermissionDialog = false },
            onGoSettings = { showPermissionDialog = false }
        )
    }
}

/**
 * 首页内容：顶栏 + 首页主体
 */
@Composable
private fun HomeContent(
    appDatabase: AppDatabase,
    openSearchView: () -> Unit,
    openNotificationView: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // 主页顶栏
        HomeTopBar(
            onSearchClick = openSearchView,
            onNotificationClick = openNotificationView
        )

        HomeEntriesContent(
            modifier = Modifier.weight(1f),
            appDatabase = appDatabase
        )
    }
}