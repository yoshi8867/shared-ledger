package com.yoshi0311.sharedledger.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 옛 판 DB 가 지금 판까지 올라가도 자료가 남는지. app/schemas 의 옛 모양에서 시작한다.
 * 4.json 은 스키마 내보내기를 켜기 전 판이라 5.json 에서 MIGRATION_4_5 가 더하는 categories.type 만 뺀 것으로 되살렸다.
 * DB 판을 올릴 때마다 Migration 을 MIGRATIONS 에 더하고 아래 LATEST 를 올린다.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun from4ToLatestKeepsData() {
        helper.createDatabase(DB, 4).use {
            it.execSQL("INSERT INTO categories (id, ledger_id, name, color, icon, is_deleted, deleted_at, created_at, updated_at, synced_at, server_id, sync_status) " +
                "VALUES (1, 7, '식비', '#FF0000', NULL, 0, NULL, 1, 1, NULL, 11, 'synced')")
            it.execSQL("INSERT INTO transactions (id, ledger_id, category_id, type, amount, date, time, description, is_deleted, deleted_at, created_at, updated_at, synced_at, server_id, sync_status) " +
                "VALUES (1, 7, 1, 'expense', 12000, 1765324800000, '12:30', '점심', 0, NULL, 1, 1, NULL, 21, 'synced')")
        }
        helper.runMigrationsAndValidate(DB, LATEST, true, *MIGRATIONS).use { db ->
            db.query("SELECT name, type, server_id FROM categories").use { c ->
                assertTrue(c.moveToFirst()); assertEquals("식비", c.getString(0)); assertEquals("expense", c.getString(1)); assertEquals(11, c.getInt(2))
            }
            db.query("SELECT category_id, amount, description, server_id FROM transactions").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0)); assertEquals(12000, c.getLong(1)); assertEquals("점심", c.getString(2)); assertEquals(21, c.getInt(3))
            }
        }
    }

    private companion object {
        const val DB = "migration-test.db"
        const val LATEST = 5   // AppDatabase 의 version
    }
}
