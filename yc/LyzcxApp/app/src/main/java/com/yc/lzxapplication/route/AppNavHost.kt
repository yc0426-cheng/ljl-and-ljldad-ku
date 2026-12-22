package com.yc.lzxapplication.route

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yc.lzxapplication.data.database.AppDatabase
import com.yc.lzxapplication.ui.home.HomeScreen
import com.yc.lzxapplication.ui.notification.NotificationScreen
import com.yc.lzxapplication.ui.search.SearchScreen
import com.yc.lzxapplication.ui.setup.SetupLoadingScreen
import com.yc.lzxapplication.ui.setup.SetupScreen
import com.yc.lzxapplication.util.isAccessibilityServiceEnabled
import com.yc.lzxapplication.util.isNotificationListenerEnabled
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** 启动阶段：检查前置条件 / 引导开启 / 进入主页 */
private enum class StartStage { CHECKING, SETUP, READY }

@Composable
fun AppNavHost() {
    val context = LocalContext.current
    var stage by remember { mutableStateOf(StartStage.CHECKING) }

    // 进入主页前先初始化：两项前置条件齐全直接放行，否则停在初始化页
    LaunchedEffect(Unit) {
        val ready = isNotificationListenerEnabled(context) &&
                isAccessibilityServiceEnabled(context)
        if (ready) {
            // 加载页至少展示一小段时间，避免闪屏
            delay(300.milliseconds)
            stage = StartStage.READY
        } else {
            delay(300.milliseconds)
            stage = StartStage.SETUP
        }
    }

    when (stage) {
        StartStage.CHECKING -> SetupLoadingScreen()

        StartStage.SETUP -> SetupScreen(
            onEnterHome = { stage = StartStage.READY }
        )

        StartStage.READY -> MainNavHost()
    }
}

@Composable
private fun MainNavHost() {
    val navController = rememberNavController()
    val context = LocalContext.current
    // 主页内部当前展示的视图：首页 / 菜单
    var currentView by rememberSaveable { mutableStateOf(Route.HOME) }
    val appDatabase = remember { AppDatabase.getInstance(context) }

    NavHost(navController = navController, startDestination = Route.HOME) {
        composable(route = Route.HOME) {
            HomeScreen(
                context = context,
                currentView = currentView,
                appDatabase = appDatabase,
                openSearchView = { navController.navigate(Route.SEARCH) },
                openNotificationView = { navController.navigate(Route.NOTIFICATION) },
                openHomeView = { currentView = Route.HOME },
                openMenuView = { currentView = Route.MENU },
                openUserView = { currentView = Route.USER },
                openSettingView = { currentView = Route.SETTING },
            )
        }

        composable(route = Route.SEARCH) {
            SearchScreen(
                appDatabase = appDatabase,
                onBack = { navController.popBackStack() })
        }

        composable(route = Route.NOTIFICATION) {
            NotificationScreen(onBack = { navController.popBackStack() })
        }
    }
}