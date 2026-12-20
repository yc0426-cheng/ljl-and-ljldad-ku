package com.yc.lzxapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yc.lzxapplication.R
import com.yc.lzxapplication.route.Route

/**
 * 主页底部导航栏
 */
@Composable
fun HomeBottomBar(
    currentView: String,
    onHomeClick: () -> Unit = {},
    onMenuClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .navigationBarsPadding()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Column(
            modifier = Modifier
                .clickable {
                    if (currentView != Route.HOME) onHomeClick()
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(R.drawable.home),
                contentDescription = "首页",
                tint = if (currentView == Route.HOME) MaterialTheme.colorScheme.primary
                else Color.Gray
            )
            Text(
                text = "首页",
                color = if (currentView == Route.HOME) Color(0xFF000000)
                else Color.Gray,
                fontWeight = if (currentView == Route.HOME) FontWeight.Bold
                else FontWeight.Normal
            )
        }

        Column(
            modifier = Modifier.clickable {
                if (currentView != Route.MENU) onMenuClick()
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(R.drawable.menu),
                contentDescription = "我的",
                tint = if (currentView == Route.MENU) MaterialTheme.colorScheme.primary
                else Color.Gray
            )

            Text(
                text = "我的",
                color = if (currentView == Route.MENU) Color(0xFF000000)
                else Color.Gray,
                fontWeight = if (currentView == Route.MENU) FontWeight.Bold
                else FontWeight.Normal
            )
        }
    }
}