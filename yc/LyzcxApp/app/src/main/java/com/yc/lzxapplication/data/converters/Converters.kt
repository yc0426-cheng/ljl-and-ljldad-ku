package com.yc.lzxapplication.data.converters

import androidx.room.TypeConverter
import com.yc.lzxapplication.data.entity.EntryType
import com.yc.lzxapplication.data.entity.PayChannel

class Converters {
    /**
     * 写入数据库
     * @param value 支付枚举类
     */
    @TypeConverter
    fun fromPayChannel(value: PayChannel): String = value.name

    /**
     * 读数据库
     */
    @TypeConverter
    fun toPayChannel(value: String): PayChannel = PayChannel.valueOf(value)

    /**
     * 写入数据库
     * @param value 收支枚举类
     */
    @TypeConverter
    fun fromEntryType(value: EntryType): String = value.name

    /**
     * 读数据库
     */
    @TypeConverter
    fun toEntryType(value: String): EntryType = EntryType.valueOf(value)
}