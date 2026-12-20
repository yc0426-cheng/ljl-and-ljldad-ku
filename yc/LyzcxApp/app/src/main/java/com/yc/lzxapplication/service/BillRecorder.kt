package com.yc.lzxapplication.service

import android.content.Context
import android.util.Log
import com.yc.lzxapplication.data.database.AppDatabase
import com.yc.lzxapplication.data.entity.EntryType
import com.yc.lzxapplication.data.entity.Orders
import com.yc.lzxapplication.data.entity.PayChannel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 通知监听与无障碍服务共用的账单解析、去重与入库工具
 */
object BillRecorder {

    private val insertMutex = Mutex()

    // 支持半角 ¥、全角 ￥ 以及千分位逗号（例如 "￥1,280.50"、"32.5元"）
    private val AMOUNT_REGEX = Regex(
        """(?:[¥￥]\s*([\d,]+(?:\.\d{1,2})?)|([\d,]+(?:\.\d{1,2})?)\s*元)"""
    )

    private val EXCLUDED_AMOUNT_LINE_HINTS = listOf(
        "余额", "可用", "手续费", "服务费", "优惠", "立减", "折扣", "满减", "限额"
    )

    /**
     * 从多段文本中提取最可能是交易主金额的数值，自动跳过余额、手续费等干扰行。
     * 同时兼容无障碍树里货币符号与数字拆分在相邻两个 TextView 的情况（如 "￥" + "5.00"）。
     */
    fun extractPrimaryAmount(texts: List<String>, allowFallback: Boolean): Double? {
        val cleaned = texts.map { it.trim() }.filter { it.isNotEmpty() }
        val candidates = mutableListOf<String>()

        var skipNextBalanceValue = false
        for (i in cleaned.indices) {
            val current = cleaned[i]
            val hasExcludedHint = EXCLUDED_AMOUNT_LINE_HINTS.any { current.contains(it) }
            if (hasExcludedHint) {
                // 如 "零钱余额" 后面紧跟的 "￥" / "100.00" 也属于余额展示，需一并跳过
                skipNextBalanceValue = parseAmountInText(current) == null
                continue
            }
            if (skipNextBalanceValue) {
                if (current == "¥" || current == "￥") {
                    continue
                }
                if (parseAmountInText(current) != null || current.matches(Regex("""[\d,]+(?:\.\d{1,2})?"""))) {
                    skipNextBalanceValue = false
                    continue
                }
                skipNextBalanceValue = false
            }

            candidates.add(current)
            val next = cleaned.getOrNull(i + 1)
            if (next != null && (current == "¥" || current == "￥" || next == "元")) {
                candidates.add("$current$next")
            }
        }

        for (line in candidates) {
            val amount = parseAmountInText(line)
            if (amount != null && amount > 0.0) return amount
        }

        if (!allowFallback) return null

        for (line in cleaned) {
            val amount = parseAmountInText(line)
            if (amount != null && amount > 0.0) return amount
        }
        return null
    }

    fun parseAmountInText(text: String): Double? {
        val match = AMOUNT_REGEX.find(text) ?: return null
        val raw = (match.groups[1]?.value ?: match.groups[2]?.value)?.replace(",", "") ?: return null
        return raw.toDoubleOrNull()
    }

    /**
     * 根据账单文本推断展示名称
     */
    fun inferCategoryName(content: String, type: EntryType): String = when {
        content.contains("红包") -> if (type == EntryType.INCOME) "收红包" else "发红包"
        content.contains("提现") -> "零钱提现"
        content.contains("退款") -> "退款"
        content.contains("转账") || content.contains("收钱") -> "转账"
        content.contains("充值") -> "充值"
        else -> if (type == EntryType.INCOME) "自动收款" else "自动消费"
    }

    /**
     * 对同一笔交易做短时间窗口去重后写入本地数据库
     */
    suspend fun recordOrder(context: Context, order: Orders, logTag: String): Boolean {
        return insertMutex.withLock {
            try {
                val dao = AppDatabase.getInstance(context.applicationContext).orderDao()
                val duplicateCount = dao.countRecentDuplicate(
                    channel = order.channel,
                    type = order.type,
                    amount = order.amount,
                    timestamp = order.timestamp
                )
                if (duplicateCount > 0) {
                    Log.i(
                        logTag,
                        "检测到15秒内重复账单，跳过入库: ${order.channel.label} ${order.type.label} ${order.amount}"
                    )
                    return@withLock false
                }
                dao.insert(order)
                Log.i(
                    logTag,
                    "入库成功: ${order.channel.label} ${order.type.label} [${order.name}] ${order.amount} (${order.externalId})"
                )
                true
            } catch (e: Exception) {
                Log.e(logTag, "入库失败: ${order.externalId}", e)
                false
            }
        }
    }
}
