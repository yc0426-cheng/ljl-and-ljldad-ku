package com.yc.lzxapplication.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.yc.lzxapplication.R

@Entity(
    tableName = "orders",
    indices = [
        Index(value = ["timestamp"]),          // 按时间排序/筛选
        Index(value = ["externalId"], unique = true)
    ]
)
data class Orders(
    // id
    @PrimaryKey
    val id: String,
    // 支付方式
    val channel: PayChannel,
    // 类别
    val type: EntryType,
    // 名称
    val name: String,
    // 金额
    val amount: Double = 0.0,
    // 描述
    val description: String = "",
    // 时间戳
    val timestamp: Long,
    // 账单id
    val externalId: String? = null,
    // 原始商家名称
    val sourceRaw: String = "",
)

/**
 * 支付方式
 */
enum class PayChannel(
    val label: String,
    val iconRes: Int
) {
    WECHAT("微信", R.drawable.wechat),
    ALIPAY("支付宝", R.drawable.alipay),
}

/**
 * 类型
 */
enum class EntryType(val label: String) { INCOME("收入"), EXPENSE("支出") }
