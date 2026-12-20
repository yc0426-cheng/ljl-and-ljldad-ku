package com.yc.lzxapplication.data.importer

import android.content.Context
import android.net.Uri
import com.yc.lzxapplication.data.database.AppDatabase
import com.yc.lzxapplication.data.entity.EntryType
import com.yc.lzxapplication.data.entity.Orders
import com.yc.lzxapplication.data.entity.PayChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

data class CsvImportResult(
    val importedCount: Int,
    val skippedCount: Int,
    val channelLabel: String
)

/**
 * 解析手机本地导出的微信 / 支付宝 CSV 账单并写入 Room 数据库
 */
object BillCsvImporter {

    private val DATE_FORMATS = listOf(
        "yyyy-MM-dd HH:mm:ss",
        "yyyy/MM/dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "yyyy/MM/dd HH:mm"
    )

    suspend fun importFromUri(context: Context, uri: Uri): CsvImportResult = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取所选文件")

        val content = decodeCsvText(bytes)
        val lines = content.lineSequence()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }
            .toList()

        val headerIndex = lines.indexOfFirst { line ->
            line.contains("交易时间") && (line.contains("金额") || line.contains("收/支"))
        }
        if (headerIndex < 0) {
            error("未识别到微信或支付宝账单表头（需包含“交易时间”和“金额”列）")
        }

        val preamble = lines.take(headerIndex).joinToString("\n")
        val headers = parseCsvLine(lines[headerIndex]).map { it.trim() }
        val channel = detectChannel(preamble, headers)

        val timeCol = headers.indexOfFirst { it.contains("交易时间") }
        val directionCol = headers.indexOfFirst { it.contains("收/支") }
        val categoryCol = headers.indexOfFirst { it == "交易分类" || it == "交易类型" }
        val counterpartyCol = headers.indexOfFirst { it == "交易对方" }
        val goodsCol = headers.indexOfFirst { it.startsWith("商品") }
        val amountCol = headers.indexOfFirst { it.startsWith("金额") }
        val orderIdCol = headers.indexOfFirst { it == "交易单号" || it == "交易订单号" }

        if (timeCol < 0 || directionCol < 0 || amountCol < 0) {
            error("账单缺少必要列（交易时间 / 收/支 / 金额）")
        }

        val parsedOrders = mutableListOf<Orders>()
        var skipped = 0

        for (line in lines.drop(headerIndex + 1)) {
            val cols = parseCsvLine(line)
            if (cols.size <= maxOf(timeCol, directionCol, amountCol)) {
                skipped++
                continue
            }

            val direction = cols.getOrNull(directionCol)?.trim().orEmpty()
            val entryType = when (direction) {
                "收入" -> EntryType.INCOME
                "支出" -> EntryType.EXPENSE
                else -> {
                    skipped++
                    continue
                }
            }

            val amount = cols.getOrNull(amountCol)
                ?.replace("¥", "")
                ?.replace("￥", "")
                ?.replace(",", "")
                ?.trim()
                ?.toDoubleOrNull()
            if (amount == null || amount <= 0.0) {
                skipped++
                continue
            }

            val timeText = cols.getOrNull(timeCol)?.trim().orEmpty()
            val timestamp = parseTimestamp(timeText) ?: run {
                skipped++
                continue
            }

            val category = cols.getOrNull(categoryCol)?.trim().orEmpty()
            val counterparty = cols.getOrNull(counterpartyCol)?.trim().orEmpty()
            val goods = cols.getOrNull(goodsCol)?.trim().orEmpty()
            val orderId = cols.getOrNull(orderIdCol)?.trim().orEmpty()

            val displayName = when {
                category.isNotEmpty() && category != "/" -> category
                counterparty.isNotEmpty() && counterparty != "/" -> counterparty
                else -> entryType.label
            }
            val desc = listOf(counterparty, goods)
                .filter { it.isNotEmpty() && it != "/" }
                .joinToString(" · ")

            val externalId = if (orderId.isNotEmpty() && orderId != "/") {
                "CSV_${channel.name}_$orderId"
            } else {
                "CSV_${channel.name}_${timestamp}_${amount}_${counterparty.hashCode()}"
            }

            parsedOrders.add(
                Orders(
                    id = UUID.randomUUID().toString(),
                    channel = channel,
                    type = entryType,
                    name = displayName,
                    amount = amount,
                    description = desc,
                    timestamp = timestamp,
                    externalId = externalId,
                    sourceRaw = counterparty
                )
            )
        }

        if (parsedOrders.isNotEmpty()) {
            AppDatabase.getInstance(context.applicationContext)
                .orderDao()
                .insertAll(parsedOrders)
        }

        CsvImportResult(
            importedCount = parsedOrders.size,
            skippedCount = skipped,
            channelLabel = channel.label
        )
    }

    private fun decodeCsvText(bytes: ByteArray): String {
        val utf8 = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        if (utf8.contains("交易时间") || utf8.contains("金额")) {
            return utf8
        }
        return bytes.toString(Charset.forName("GBK")).removePrefix("\uFEFF")
    }

    private fun detectChannel(preamble: String, headers: List<String>): PayChannel {
        if (preamble.contains("支付宝") || headers.any { it == "收/付款方式" || it == "交易分类" }) {
            return PayChannel.ALIPAY
        }
        return PayChannel.WECHAT
    }

    private fun parseTimestamp(raw: String): Long? {
        for (pattern in DATE_FORMATS) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.CHINA).apply { isLenient = false }
                val date = sdf.parse(raw)
                if (date != null) return date.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        result.add(sb.toString())
        return result
    }
}
