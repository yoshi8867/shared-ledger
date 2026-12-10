package com.yoshi0311.sharedledger.data.update

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.yoshi0311.sharedledger.data.datastore.dataStore
import com.yoshi0311.sharedledger.data.db.AppDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 자료 내보내기·들여오기(zip). 가계부 DB 와 설정(DataStore "auth" 중 로그인 토큰을 뺀 것)을 싣는다.
 * 로그인 토큰은 싣지 않는다 — 들여와도 지금 로그인은 그대로 두고, 새 폰에서는 다시 로그인한다.
 * zip 은 암호화하지 않으므로 거래 내역이 그대로 들어 있다. 받은 사람만 둘 곳에 둔다.
 * 블로킹 — IO 스레드에서 부른다.
 */
@Singleton
class Backup @Inject constructor(@ApplicationContext private val ctx: Context, private val db: AppDatabase) {
    private val dbFile get() = ctx.getDatabasePath(DB)
    val beforeUpdate get() = File(ctx.filesDir, "before-update.zip")

    fun export(out: OutputStream) {
        // WAL 에 남은 것을 본 파일로 모은 뒤 본 파일만 싣는다
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val prefs = runBlocking { ctx.dataStore.data.first() }
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry(DB)); dbFile.inputStream().use { it.copyTo(z) }; z.closeEntry()
            z.putNextEntry(ZipEntry(SETTINGS)); z.write(prefsToJson(prefs).toString().toByteArray()); z.closeEntry()
        }
    }

    /** 업데이트 설치 직전에 폰 안(앱 전용 칸)에 남겨 두는 사본. 설정의 「업데이트 전으로 되돌리기」가 읽는다 */
    fun exportBeforeUpdate(): File = beforeUpdate.also { f -> f.outputStream().use { export(it) } }

    /**
     * zip 을 펼쳐 지금 자료를 갈아 끼운다. 성공하면 앱을 다시 켜야 한다(열린 DB 를 버리려고).
     * 지금 앱보다 새 판의 DB 는 받지 않는다(열 수 없어 앱이 멈춘다). 옛 판 DB 는 Room 이 Migration 으로 올린다.
     */
    fun import(input: InputStream): String? {
        val tmp = File(ctx.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        try {
            ZipInputStream(input).use { z ->
                generateSequence { z.nextEntry }.forEach { e ->   // 아는 이름만 받는다(경로 넘나들기 막기)
                    if (!e.isDirectory && e.name in setOf(DB, SETTINGS)) File(tmp, e.name).outputStream().use { z.copyTo(it) }
                }
            }
            val newDb = File(tmp, DB)
            if (!newDb.isFile) return "공유가계부에서 내보낸 zip이 아닙니다(가계부 DB가 없음)"
            val ver = runCatching {
                SQLiteDatabase.openDatabase(newDb.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
            }.getOrNull() ?: return "가계부 DB를 열 수 없습니다"
            if (ver > db.openHelper.readableDatabase.version) return "더 새 판의 앱에서 내보낸 자료입니다. 앱을 먼저 업데이트해 주세요"
            val settings = File(tmp, SETTINGS).takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }

            db.close()
            listOf("-wal", "-shm", "-journal").forEach { File(dbFile.path + it).delete() }
            newDb.copyTo(dbFile, overwrite = true)
            // 설정은 덮어쓰기만 한다(지우지 않는다). 동기화 지점(last_synced_at_*)도 DB 와 같은 때의 것이 들어온다
            if (settings != null) runBlocking { ctx.dataStore.edit { p -> jsonToPrefs(settings, p) } }
            return null
        } finally {
            tmp.deleteRecursively()
        }
    }

    companion object {
        const val DB = "shared_ledger.db"
        private const val SETTINGS = "settings.json"
        /** 내보내지 않고, 들여올 때도 건드리지 않는 키 */
        private val SECRET = setOf("access_token", "refresh_token")

        /** {"이름": {"t": 형, "v": 값}} */
        private fun prefsToJson(p: Preferences) = JSONObject().apply {
            for ((k, v) in p.asMap()) if (k.name !in SECRET) {
                val t = when (v) { is String -> "s"; is Long -> "l"; is Int -> "i"; is Boolean -> "b"; is Float -> "f"; is Double -> "d"; is Set<*> -> "ss"; else -> continue }
                put(k.name, JSONObject().put("t", t).put("v", if (v is Set<*>) JSONArray(v.toList()) else v))
            }
        }

        private fun jsonToPrefs(j: JSONObject, p: androidx.datastore.preferences.core.MutablePreferences) {
            for (name in j.keys()) if (name !in SECRET) {
                val e = j.getJSONObject(name)
                when (e.getString("t")) {
                    "s" -> p[stringPreferencesKey(name)] = e.getString("v")
                    "l" -> p[longPreferencesKey(name)] = e.getLong("v")
                    "i" -> p[intPreferencesKey(name)] = e.getInt("v")
                    "b" -> p[booleanPreferencesKey(name)] = e.getBoolean("v")
                    "f" -> p[floatPreferencesKey(name)] = e.getDouble("v").toFloat()
                    "d" -> p[doublePreferencesKey(name)] = e.getDouble("v")
                    "ss" -> p[stringSetPreferencesKey(name)] = e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                }
            }
        }
    }
}
