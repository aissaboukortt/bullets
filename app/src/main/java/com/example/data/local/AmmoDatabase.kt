package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [AmmoSheetEntity::class, AmmoRowEntity::class, AmmoMovementEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AmmoDatabase : RoomDatabase() {
    abstract fun ammoDao(): AmmoDao

    companion object {
        @Volatile
        private var INSTANCE: AmmoDatabase? = null

        fun getInstance(context: Context): AmmoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AmmoDatabase::class.java,
                    "ammo_ledger.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
