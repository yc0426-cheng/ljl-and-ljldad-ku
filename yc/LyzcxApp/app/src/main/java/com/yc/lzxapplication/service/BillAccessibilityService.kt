package com.yc.lzxapplication.service

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.yc.lzxapplication.data.entity.EntryType
import com.yc.lzxapplication.data.entity.Orders
import com.yc.lzxapplication.data.entity.PayChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 无障碍自动记账服务：
 * 补充识别微信发红包、零钱提现、前台扫码付款等不在通知栏吐金额的支付结果页
 */
class BillAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var lastScanElapsedMs: Long = 0L
    private var lastCapturedKey: String = ""
    private var lastCapturedElapsedMs: Long = 0L
    private var lastLoggedTraceKey: String = ""
    private var lastLoggedTraceMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "无障碍自动记账服务已连接")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        val channel = when (pkg) {
            "com.tencent.mm" -> PayChannel.WECHAT
            "com.eg.android.AlipayGphone" -> PayChannel.ALIPAY
            else -> return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            nowElapsed - lastScanElapsedMs < CONTENT_SCAN_THROTTLE_MS
        ) {
            return
        }
        lastScanElapsedMs = nowElapsed

        // 逐个窗口独立收集与解析，避免底层"塞钱进红包"窗口屏蔽顶层"支付成功"弹窗
        val windowTextGroups = collectWindowTextGroups(pkg)
        if (windowTextGroups.isEmpty()) return

        var parsed: Orders? = null
        for (texts in windowTextGroups) {
            logTraceIfRelevant(channel, texts, nowElapsed)
            parsed = parseScreenBill(channel, texts, System.currentTimeMillis())
            if (parsed != null) break
        }
        parsed ?: return

        val captureKey = "${parsed.channel.name}_${parsed.type.name}_${parsed.amount}"
        if (captureKey == lastCapturedKey && nowElapsed - lastCapturedElapsedMs < DUPLICATE_COOLDOWN_MS) {
            return
        }
        lastCapturedKey = captureKey
        lastCapturedElapsedMs = nowElapsed

        serviceScope.launch {
            BillRecorder.recordOrder(applicationContext, parsed, TAG)
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "无障碍自动记账服务被中断")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "无障碍自动记账服务销毁")
        serviceScope.cancel()
    }

    private fun collectWindowTextGroups(targetPackage: String): List<List<String>> {
        val groups = mutableListOf<List<String>>()
        val seenRoots = mutableListOf<AccessibilityNodeInfo>()

        rootInActiveWindow?.let { activeRoot ->
            if (activeRoot.packageName?.toString() == targetPackage) {
                seenRoots.add(activeRoot)
            }
        }

        try {
            // 倒序遍历 windows，优先检查最上层弹窗/浮层
            windows?.asReversed()?.forEach { window ->
                val root = window.root ?: return@forEach
                if (root.packageName?.toString() == targetPackage && seenRoots.none { it == root }) {
                    seenRoots.add(root)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "读取窗口列表失败", e)
        }

        for (root in seenRoots) {
            val out = LinkedHashSet<String>()
            traverseNode(root, depth = 0, out = out)
            if (out.isNotEmpty()) {
                groups.add(out.toList())
            }
        }
        return groups
    }

    private fun logTraceIfRelevant(channel: PayChannel, texts: List<String>, nowElapsed: Long) {
        val joined = texts.joinToString(" ")
        if (TRACE_HINTS.none { joined.contains(it) }) return
        val preview = texts.take(15).joinToString(" | ")
        if (preview == lastLoggedTraceKey && nowElapsed - lastLoggedTraceMs < 1500L) return
        lastLoggedTraceKey = preview
        lastLoggedTraceMs = nowElapsed
        Log.i(TAG, "屏幕文本(${channel.label}): [$preview]")
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo?,
        depth: Int,
        out: MutableSet<String>
    ) {
        if (node == null || depth > MAX_TRAVERSE_DEPTH || out.size >= MAX_TEXT_NODES) return

        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty()) {
            out.add(text)
        }
        val desc = node.contentDescription?.toString()?.trim()
        if (!desc.isNullOrEmpty() && desc != text) {
            out.add(desc)
        }

        for (i in 0 until node.childCount) {
            if (out.size >= MAX_TEXT_NODES) break
            traverseNode(node.getChild(i), depth + 1, out)
        }
    }

    private fun parseScreenBill(
        channel: PayChannel,
        texts: List<String>,
        timestamp: Long
    ): Orders? {
        val joined = texts.joinToString(" ")

        // 仍在输入金额、待确认或账单列表页面时直接跳过，防止未付款前误记账
        val preHit = PRE_PAYMENT_OR_LIST_KEYWORDS.firstOrNull { joined.contains(it) }
        if (preHit != null) {
            return null
        }

        val isExpenseResult = EXPENSE_RESULT_KEYWORDS.any { joined.contains(it) }
        val incomeHit = INCOME_RESULT_KEYWORDS.firstOrNull { joined.contains(it) }
        val isIncomeResult = incomeHit != null
        if (!isExpenseResult && !isIncomeResult) {
            return null
        }

        val amount = BillRecorder.extractPrimaryAmount(texts, allowFallback = false)
        if (amount == null) {
            Log.i(TAG, "命中结果页但未解析到金额: ${texts.take(15)}")
            return null
        }
        val type = if (isIncomeResult && !isExpenseResult) EntryType.INCOME else EntryType.EXPENSE
        val name = BillRecorder.inferCategoryName(joined, type)
        val summary = texts.take(8).joinToString(" | ").take(120)

        Log.i(
            TAG,
            "屏幕识别命中: channel=${channel.label}, type=${type.label}, name=$name, amount=$amount, " +
                "incomeHit=$incomeHit"
        )

        return Orders(
            id = UUID.randomUUID().toString(),
            channel = channel,
            type = type,
            name = name,
            amount = amount,
            description = summary,
            timestamp = timestamp,
            externalId = "A11Y_${channel.name}_${timestamp / 1000}_$amount"
        )
    }

    companion object {
        private const val TAG = "BillA11y"
        private const val CONTENT_SCAN_THROTTLE_MS = 300L
        private const val DUPLICATE_COOLDOWN_MS = 15_000L
        private const val MAX_TRAVERSE_DEPTH = 20
        private const val MAX_TEXT_NODES = 120

        private val TRACE_HINTS = listOf(
            "红包", "支付", "付款", "提现", "转账", "收款", "到账", "¥", "￥", "元"
        )

        private val PRE_PAYMENT_OR_LIST_KEYWORDS = listOf(
            "塞钱进红包",
            "全部提现",
            "立即支付",
            "确认付款",
            "确认支付",
            "请输入支付密码",
            "输入支付密码",
            "全部账单",
            "月账单",
            // 聊天页特征：历史红包/转账气泡里也带金额和"已收钱"，不能当结果页
            "发送",
            "按住 说话",
            "按住说话",
            "语音输入",
            "聊天信息"
        )

        private val EXPENSE_RESULT_KEYWORDS = listOf(
            "支付成功",
            "付款成功",
            "交易成功",
            "转账成功",
            "已支付",
            "已付款",
            "待对方收款",
            "待确认收款",
            "提现申请已提交",
            "提现已发起",
            "零钱提现已发起",
            "零钱提现申请已提交",
            "提现成功"
        )

        private val INCOME_RESULT_KEYWORDS = listOf(
            "收款成功",
            "已存入零钱",
            "对方已退还",
            "退款成功",
            "到账成功"
        )
    }
}
