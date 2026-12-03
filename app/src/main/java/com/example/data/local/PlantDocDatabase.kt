package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.PlantScan

@Database(entities = [PlantScan::class], version = 5, exportSchema = false)
abstract class PlantDocDatabase : RoomDatabase() {
    abstract fun plantScanDao(): PlantScanDao

    companion object {
        @Volatile
        private var instance: PlantDocDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE plant_scans ADD COLUMN language TEXT NOT NULL DEFAULT 'ENGLISH'"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE plant_scans ADD COLUMN recoveryCarePlan TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE plant_scans ADD COLUMN plantName TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE plant_scans ADD COLUMN sevenDayPlanJson TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): PlantDocDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PlantDocDatabase::class.java,
                    "plantdoc_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
