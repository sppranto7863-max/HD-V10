package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [AnalysisEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun analysisDao(): AnalysisDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE analysis_history ADD COLUMN candleId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE analysis_history ADD COLUMN predictionType TEXT NOT NULL DEFAULT 'FINAL'")
                db.execSQL("ALTER TABLE analysis_history ADD COLUMN signalStatus TEXT NOT NULL DEFAULT 'WAIT'")
                db.execSQL("ALTER TABLE analysis_history ADD COLUMN confidenceScore REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE analysis_history ADD COLUMN failedLayers TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hd_trading_pro_bot_v7.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
