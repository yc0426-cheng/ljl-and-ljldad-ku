package com.yc.lzxapplication.ui.menu

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.yc.lzxapplication.R
import com.yc.lzxapplication.data.importer.BillCsvImporter
import com.yc.lzxapplication.style.MenuItem
import com.yc.lzxapplication.ui.setup.SetupStepRow
import com.yc.lzxapplication.ui.setup.SetupStepState
import com.yc.lzxapplication.util.isAccessibilityServiceEnabled
import com.yc.lzxapplication.util.isNotificationListenerEnabled
import com.yc.lzxapplication.util.openAccessibilitySettings
import com.yc.lzxapplication.util.openNotificationListenerSettings
import kotlinx.coroutines.launch

@Composable
fun MenuScreen(
    openUserView: () -> Unit,
    openSettingView: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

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
    var showSetupDialog by remember { mutableStateOf(false) }

    val refreshPermissionStates: () -> Unit = {
        notificationStep =
            if (isNotificationListenerEnabled(context)) SetupStepState.ON else SetupStepState.OFF
        accessibilityStep =
            if (isAccessibilityServiceEnabled(context)) SetupStepState.ON else SetupStepState.OFF
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissionStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        coroutineScope.launch {
            runCatching {
                BillCsvImporter.importFromUri(context, uri)
            }.onSuccess { result ->
                Toast.makeText(
                    context,
                    "已解析${result.channelLabel}账单：导入 ${result.importedCount} 条，跳过 ${result.skippedCount} 条",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { e ->
                Toast.makeText(
                    context,
                    "导入失败：${e.message ?: "文件格式不支持"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ProfileCard()

        // 设置条目栏
        LazyColumn(modifier = Modifier.weight(1f)) {
            item {
                val enabledCount = listOf(notificationStep, accessibilityStep)
                    .count { it == SetupStepState.ON }
                MenuItem(
                    function = { showSetupDialog = true },
                    description = "自动记账前置开关（$enabledCount/2 已开启）",
                    leftDrawable = R.drawable.settings,
                    rightDrawable = R.drawable.chevron_right
                )
            }

            item {
                MenuItem(
                    function = {
                        importCsvLauncher.launch(
                            arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")
                        )
                    },
                    description = "导入微信 / 支付宝账单 (CSV)",
                    leftDrawable = R.drawable.upload,
                    rightDrawable = R.drawable.chevron_right
                )
            }

            item {
                MenuItem(
                    openUserView,
                    "个人页面",
                    R.drawable.person,
                    R.drawable.chevron_right
                )
            }

            item {
                MenuItem(
                    openSettingView,
                    "设置页面",
                    R.drawable.settings,
                    R.drawable.chevron_right
                )
            }

            item {
                MenuItem(
                    openSettingView,
                    "关于APP",
                    R.drawable.priority_high,
                    R.drawable.chevron_right
                )
            }
        }
    }

    if (showSetupDialog) {
        AutoRecordSetupDialog(
            notificationStep = notificationStep,
            accessibilityStep = accessibilityStep,
            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
            onOpenAccessibilitySettings = { openAccessibilitySettings(context) },
            onRefresh = refreshPermissionStates,
            onDismiss = { showSetupDialog = false }
        )
    }
}

/**
 * 自动记账前置开关弹窗：展示两项前置条件的状态并提供跳转入口
 */
@Composable
private fun AutoRecordSetupDialog(
    notificationStep: SetupStepState,
    accessibilityStep: SetupStepState,
    onOpenNotificationSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val doneCount = listOf(notificationStep, accessibilityStep)
        .count { it == SetupStepState.ON }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape = RoundedCornerShape(16.dp))
                .background(color = MaterialTheme.colorScheme.surface)
                .padding(20.dp)
        ) {
            Text(
                text = "开启自动记账",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "已完成 $doneCount/2 项，全部完成后才能自动记录",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            SetupStepRow(
                index = 1,
                title = "通知使用权",
                description = "读取微信 / 支付宝支付通知",
                state = notificationStep,
                doneText = "已开启",
                actionText = "去开启",
                onAction = onOpenNotificationSettings
            )
            SetupStepRow(
                index = 2,
                title = "无障碍服务",
                description = "识别红包、提现、扫码付款结果页",
                state = accessibilityStep,
                doneText = "已开启",
                actionText = "去开启",
                onAction = onOpenAccessibilitySettings
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onRefresh) {
                    Text("重新检测")
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        }
    }
}

/**
 * 个人信息卡片：头像 + 名字 + 描述
 * 单击头像放大预览，长按头像从相册更换
 */
@Composable
fun ProfileCard(
    name: String = "无名之人",
    description: String = "这里是描述信息...",
    defaultAvatarRes: Int = R.drawable.person
) {
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var showBigAvatar by remember { mutableStateOf(false) }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
        }
    }

    // 头像数据源：选过相册就显示相册图，否则用默认资源
    val avatarModel = selectedImageUri ?: defaultAvatarRes

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 35.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(12.dp)
            )
            .clip(shape = RoundedCornerShape(12.dp))
            .background(color = MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = avatarModel,
            contentDescription = "头像，点击放大",
            modifier = Modifier
                .size(72.dp)
                .clip(shape = CircleShape)
                .background(color = MaterialTheme.colorScheme.surfaceVariant)
                .combinedClickable(
                    onClick = { showBigAvatar = true },
                    onLongClick = {
                        pickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ),
            contentScale = ContentScale.Crop,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // 放大预览弹窗：点图片或点外部关闭
    if (showBigAvatar) {
        Dialog(onDismissRequest = { showBigAvatar = false }) {
            AsyncImage(
                model = avatarModel,
                contentDescription = "放大的头像，点击关闭",
                modifier = Modifier
                    .size(280.dp)
                    .clip(shape = RoundedCornerShape(16.dp))
                    .background(color = Color.White)
                    .clickable { showBigAvatar = false },
                contentScale = ContentScale.Crop,
            )
        }
    }
}