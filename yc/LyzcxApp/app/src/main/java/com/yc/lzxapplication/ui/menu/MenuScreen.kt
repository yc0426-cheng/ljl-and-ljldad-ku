package com.yc.lzxapplication.ui.menu

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.yc.lzxapplication.service.BillNotificationListenerService
import com.yc.lzxapplication.style.MenuItem
import com.yc.lzxapplication.util.canWriteSecureSettings
import com.yc.lzxapplication.util.ensureAccessibilityServiceEnabled
import com.yc.lzxapplication.util.isAccessibilityServiceEnabled
import com.yc.lzxapplication.util.isNotificationListenerEnabled
import com.yc.lzxapplication.util.openAccessibilitySettings
import com.yc.lzxapplication.util.openNotificationListenerSettings
import com.yc.lzxapplication.util.tryEnableNotificationListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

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
    var secureStep by remember {
        mutableStateOf(
            if (canWriteSecureSettings(context)) SetupStepState.ON else SetupStepState.OFF
        )
    }
    var autoSetupRunning by remember { mutableStateOf(false) }
    var showSetupDialog by remember { mutableStateOf(false) }

    val refreshPermissionStates: () -> Unit = {
        notificationStep =
            if (isNotificationListenerEnabled(context)) SetupStepState.ON else SetupStepState.OFF
        accessibilityStep =
            if (isAccessibilityServiceEnabled(context)) SetupStepState.ON else SetupStepState.OFF
        secureStep =
            if (canWriteSecureSettings(context)) SetupStepState.ON else SetupStepState.OFF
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

    val copyGrantCommand: () -> Unit = {
        val command = "adb shell pm grant ${context.packageName} " +
            "android.permission.WRITE_SECURE_SETTINGS"
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("adb", command))
        Toast.makeText(context, "命令已复制，执行后点「重新检测」", Toast.LENGTH_LONG).show()
    }

    // 一键开启：按依赖顺序依次执行，每步结果实时反映到弹窗
    val runAutoSetup: () -> Unit = {
        if (!autoSetupRunning) {
            autoSetupRunning = true
            coroutineScope.launch {
                if (!canWriteSecureSettings(context)) {
                    // 缺少写入权限时另外两项也无法自动完成，引导一次性的 adb 授权
                    secureStep = SetupStepState.MANUAL
                    notificationStep = SetupStepState.MANUAL
                    accessibilityStep = SetupStepState.MANUAL
                    copyGrantCommand()
                } else {
                    secureStep = SetupStepState.ON

                    accessibilityStep = SetupStepState.RUNNING
                    withContext(Dispatchers.IO) {
                        ensureAccessibilityServiceEnabled(context)
                    }
                    delay(800.milliseconds)
                    accessibilityStep = if (isAccessibilityServiceEnabled(context)) {
                        SetupStepState.ON
                    } else {
                        SetupStepState.MANUAL
                    }

                    notificationStep = SetupStepState.RUNNING
                    withContext(Dispatchers.IO) {
                        tryEnableNotificationListener(context)
                    }
                    delay(1500.milliseconds)
                    notificationStep = when {
                        BillNotificationListenerService.isConnected -> SetupStepState.ON
                        isNotificationListenerEnabled(context) -> SetupStepState.MANUAL
                        else -> SetupStepState.OFF
                    }
                }
                autoSetupRunning = false
            }
        }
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
                val enabledCount = listOf(notificationStep, accessibilityStep, secureStep)
                    .count { it == SetupStepState.ON }
                MenuItem(
                    function = { showSetupDialog = true },
                    description = "自动记账前置开关（$enabledCount/3 已开启）",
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
            secureStep = secureStep,
            autoSetupRunning = autoSetupRunning,
            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
            onOpenAccessibilitySettings = { openAccessibilitySettings(context) },
            onCopyGrantCommand = copyGrantCommand,
            onAutoSetup = runAutoSetup,
            onRefresh = refreshPermissionStates,
            onDismiss = { showSetupDialog = false }
        )
    }
}

/**
 * 步骤状态：未开启 / 执行中 / 已开启 / 自动开启未成功需手动处理
 */
private enum class SetupStepState { OFF, RUNNING, ON, MANUAL }

/**
 * 自动记账前置开关弹窗：一键开启并逐项显示执行结果
 */
@Composable
private fun AutoRecordSetupDialog(
    notificationStep: SetupStepState,
    accessibilityStep: SetupStepState,
    secureStep: SetupStepState,
    autoSetupRunning: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onCopyGrantCommand: () -> Unit,
    onAutoSetup: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val steps = listOf(notificationStep, accessibilityStep, secureStep)
    val doneCount = steps.count { it == SetupStepState.ON }
    val manualCount = steps.count { it == SetupStepState.MANUAL }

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
                text = when {
                    autoSetupRunning -> "正在自动开启，已完成 $doneCount/3 项"
                    manualCount > 0 -> "已完成 $doneCount/3 项，$manualCount 项需手动处理"
                    else -> "已完成 $doneCount/3 项，全部完成后才能自动记录"
                },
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
            SetupStepRow(
                index = 3,
                title = "写入安全设置权限",
                description = "自动开启与掉线恢复依赖该权限",
                state = secureStep,
                doneText = "已授权",
                actionText = "复制命令",
                onAction = onCopyGrantCommand
            )

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onAutoSetup,
                enabled = !autoSetupRunning,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (autoSetupRunning) "正在开启…" else "一键开启")
            }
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
 * 单个前置步骤行：左侧步骤说明，右侧显示执行状态或操作入口
 */
@Composable
private fun SetupStepRow(
    index: Int,
    title: String,
    description: String,
    state: SetupStepState,
    doneText: String,
    actionText: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$index. $title",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when (state) {
            SetupStepState.ON -> Text(
                text = doneText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )

            SetupStepState.RUNNING -> Text(
                text = "执行中…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                )
            ) {
                Text(text = actionText, style = MaterialTheme.typography.bodySmall)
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