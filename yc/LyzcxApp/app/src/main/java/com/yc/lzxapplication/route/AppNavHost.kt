package com.yc.lzxapplication.route

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yc.lzxapplication.ui.home.HomeScreen
import com.yc.lzxapplication.ui.notification.NotificationScreen
import com.yc.lzxapplication.ui.search.SearchScreen

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    // 主页内部当前展示的视图：首页 / 菜单
    var currentView by rememberSaveable { mutableStateOf(Route.HOME) }

    NavHost(navController = navController, startDestination = Route.HOME) {
        composable(route = Route.HOME) {
            HomeScreen(
                currentView = currentView,
                openSearchView = { navController.navigate(Route.SEARCH) },
                openNotificationView = { navController.navigate(Route.NOTIFICATION) },
                openHomeView = { currentView = Route.HOME },
                openMenuView = { currentView = Route.MENU },
                openUserView = { currentView = Route.USER },
                openSettingView = { currentView = Route.SETTING },
            )
        }

        composable(route = Route.SEARCH) {
            SearchScreen(onBack = { navController.popBackStack() })
        }

        composable(route = Route.NOTIFICATION) {
            NotificationScreen(onBack = { navController.popBackStack() })
        }
    }
}