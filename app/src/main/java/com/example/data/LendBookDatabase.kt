package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [BorrowerEntity::class, PaymentEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class LendBookDatabase : RoomDatabase() {
    abstract fun lendBookDao(): LendBookDao

    companion object {
        @Volatile
        private var INSTANCE: LendBookDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE borrowers ADD COLUMN interestType TEXT NOT NULL DEFAULT 'SIMPLE'"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE borrowers ADD COLUMN interestMode TEXT NOT NULL DEFAULT 'FIXED'"
                )
                db.execSQL(
                    "ALTER TABLE borrowers ADD COLUMN contactKey TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "UPDATE borrowers SET contactKey = LOWER(TRIM(name)) || '|' || TRIM(phone) WHERE contactKey = ''"
                )
            }
        }

        fun getInstance(context: Context): LendBookDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LendBookDatabase::class.java,
                    "lendbook.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
