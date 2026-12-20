package com.yc.lzxapplication.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.yc.lzxapplication.data.entity.Orders
import kotlinx.coroutines.flow.Flow

@Dao
interface OrderDao {

    /**
     * 获取收支条目
     */
    @Query("SELECT * FROM orders ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<Orders>>

    /**
     * 导入单条数据 静默跳过，保存旧数据
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: Orders)

    /**
     * 导入所有数据
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entries: List<Orders>)

    /**
     * 检查指定时间窗口内是否已存在同渠道、同类型、同金额的记录，避免通知与无障碍重复入库
     */
    @Query(
        """
        SELECT COUNT(*) FROM orders
        WHERE channel = :channel
          AND type = :type
          AND ABS(amount - :amount) < 0.001
          AND ABS(timestamp - :timestamp) <= :windowMillis
        """
    )
    suspend fun countRecentDuplicate(
        channel: com.yc.lzxapplication.data.entity.PayChannel,
        type: com.yc.lzxapplication.data.entity.EntryType,
        amount: Double,
        timestamp: Long,
        windowMillis: Long = 15_000L
    ): Int
}