package com.yc.lzxapplication.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yc.lzxapplication.data.entity.EntryType
import com.yc.lzxapplication.data.entity.Orders
import com.yc.lzxapplication.data.entity.PayChannel
import com.yc.lzxapplication.util.ensureAccessibilityServiceEnabled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 监听与解析服务类
 */
class BillNotificationListenerService: NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var accessibilityWatchdog: Job? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        Log.i(TAG, "通知监听服务已连接")
        startAccessibilityWatchdog()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
        Log.w(TAG, "通知监听服务已断开")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val channel = when (sbn.packageName) {
            "com.tencent.mm" -> PayChannel.WECHAT
            "com.eg.android.AlipayGphone" -> PayChannel.ALIPAY
            else -> {
                Log.i(TAG, "忽略非目标应用通知: pkg=${sbn.packageName}")
                return
            }
        }

        val extras = sbn.notification.extras
        if (extras == null) {
            Log.i(TAG, "收到${channel.label}通知但 extras 为空")
            return
        }
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        Log.i(
            TAG,
            "收到${channel.label}通知: title=[$title], text=[$text], bigText=[$bigText], lines=${textLines.size}, postTime=${sbn.postTime}"
        )

        val parts = buildList {
            if (title.isNotBlank()) add(title.trim())
            if (text.isNotBlank()) add(text.trim())
            if (bigText.isNotBlank() && bigText.trim() != text.trim()) add(bigText.trim())
            textLines.forEach { line ->
                if (line != text.trim() && line != bigText.trim()) add(line)
            }
        }
        if (parts.isEmpty()) {
            Log.i(TAG, "${channel.label}通知内容全为空，跳过")
            return
        }

        val parsed = parseBill(channel, parts, sbn.postTime) ?: return

        serviceScope.launch {
            BillRecorder.recordOrder(applicationContext, parsed, TAG)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isConnected = false
        Log.i(TAG, "通知监听服务销毁")
        serviceScope.cancel()
    }

    /** 借通知监听的常驻生命周期，定期检查并恢复被系统关闭的无障碍服务 */
    private fun startAccessibilityWatchdog() {
        if (accessibilityWatchdog?.isActive == true) return
        accessibilityWatchdog = serviceScope.launch {
            while (isActive) {
                ensureAccessibilityServiceEnabled(applicationContext)
                delay(ACCESSIBILITY_WATCHDOG_INTERVAL_MS)
            }
        }
    }

    private fun parseBill(channel: PayChannel, parts: List<String>, postTime: Long): Orders? {
        val content = parts.joinToString(" ")
        // 过滤非账单通知（如普通聊天消息）
        val billKeywords = listOf("支付", "付款", "消费", "收款", "到账", "转账", "退款", "提现", "红包", "元")
        if (billKeywords.none { content.contains(it) }) {
            Log.i(TAG, "未命中账单关键词，跳过: [$content]")
            return null
        }

        val amount = BillRecorder.extractPrimaryAmount(parts, allowFallback = true)
        if (amount == null || amount <= 0.0) {
            Log.i(TAG, "未匹配到有效金额，跳过: [$content]")
            return null
        }

        val isIncome = listOf("收款", "到账", "收入", "退款").any { content.contains(it) }
        val type = if (isIncome) EntryType.INCOME else EntryType.EXPENSE
        val name = BillRecorder.inferCategoryName(content, type)

        // 用渠道 + 时间戳(秒级) + 金额生成指纹，防止同一条通知更新时重复记账
        val externalId = "${channel.name}_${postTime / 1000}_$amount"
        Log.i(TAG, "解析成功: channel=${channel.label}, type=${type.label}, name=$name, amount=$amount, externalId=$externalId")

        return Orders(
            id = UUID.randomUUID().toString(),
            channel = channel,
            type = type,
            name = name,
            amount = amount,
            description = content,
            timestamp = postTime,
            externalId = externalId
        )
    }

    companion object {
        private const val TAG = "BillListener"
        private const val ACCESSIBILITY_WATCHDOG_INTERVAL_MS = 60_000L

        /** 通知监听是否真的被系统绑定，用于区分写入设置成功但系统未生效的情况 */
        @Volatile
        var isConnected: Boolean = false
            private set
    }
}