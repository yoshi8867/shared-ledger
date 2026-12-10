package com.yoshi0311.sharedledger.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yoshi0311.sharedledger.data.db.converter.DateConverter
import com.yoshi0311.sharedledger.data.db.dao.CategoryDao
import com.yoshi0311.sharedledger.data.db.dao.PendingNotificationDao
import com.yoshi0311.sharedledger.data.db.dao.TransactionDao
import com.yoshi0311.sharedledger.data.db.entity.CategoryEntity
import com.yoshi0311.sharedledger.data.db.entity.PendingNotificationEntity
import com.yoshi0311.sharedledger.data.db.entity.TransactionEntity

internal val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE categories ADD COLUMN type TEXT NOT NULL DEFAULT 'expense'")
    }
}

/** 모든 Migration. MigrationTest 도 이 목록으로 올린다 */
internal val MIGRATIONS = arrayOf(MIGRATION_4_5)

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        PendingNotificationEntity::class
    ],
    version = 5,
    exportSchema = true   // app/schemas/<판>.json — 다음 판의 Migration 시험(MigrationTest)이 읽는다
)
@TypeConverters(DateConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun pendingNotificationDao(): PendingNotificationDao

    companion object {
        @Volatile
        private var Instance: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return Instance ?: synchronized(this) {
                Room.databaseBuilder(
                    context,
                    AppDatabase::class.java,
                    "shared_ledger.db"
                )
                    // 판을 올릴 때마다 Migration 을 직접 써서 MIGRATIONS 에 더한다. 지우고 다시 만드는(destructive) 길은 두지 않는다 —
                    // Migration 이 빠지면 자료를 지우는 대신 앱이 멈추고, 자료는 남아 다음 판에서 고칠 수 있다
                    .addMigrations(*MIGRATIONS)
                    .build()
                    .also { Instance = it }
            }
        }
    }
}
