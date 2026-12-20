package com.yc.lzxapplication.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yc.lzxapplication.data.converters.Converters
import com.yc.lzxapplication.data.dao.OrderDao
import com.yc.lzxapplication.data.entity.Orders

@Database(
    entities = [Orders::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase: RoomDatabase() {
    abstract fun orderDao(): OrderDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context) : AppDatabase {
            return INSTANCE ?:
            synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "lyzcx_bill.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}