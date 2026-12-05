// android.database.sqlite on sqlite-jdbc: the calls upstream's Databases.kt makes.
@file:Suppress("unused", "UNUSED_PARAMETER")

package android.database.sqlite

import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.os.CancellationSignal
import android.os.OperationCanceledException
import org.sqlite.SQLiteConfig
import org.sqlite.SQLiteErrorCode
import org.sqlite.SQLiteOpenMode
import java.io.Closeable
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException

open class SQLiteException(message: String? = null, cause: Throwable? = null) : RuntimeException(message, cause)
class SQLiteConstraintException(message: String?, cause: Throwable? = null) : SQLiteException(message, cause)
class SQLiteDatabaseLockedException(message: String?, cause: Throwable? = null) : SQLiteException(message, cause)

/** Turns a JDBC error into the Android exception upstream catches. */
internal fun translate(e: SQLException, signal: CancellationSignal? = null): RuntimeException {
    if (signal?.isCanceled == true) return OperationCanceledException()
    val code = (e as? org.sqlite.SQLiteException)?.resultCode
    val msg = e.message?.removePrefix("[SQLITE_ERROR] SQL error or missing database ")?.removeSurrounding("(", ")") ?: "SQLite error"
    return when {
        code == SQLiteErrorCode.SQLITE_INTERRUPT -> OperationCanceledException()
        code?.name?.startsWith("SQLITE_BUSY") == true || code?.name?.startsWith("SQLITE_LOCKED") == true -> SQLiteDatabaseLockedException(msg, e)
        code?.name?.startsWith("SQLITE_CONSTRAINT") == true -> SQLiteConstraintException(msg, e)
        else -> SQLiteException(msg, e)
    }
}

class SQLiteDatabase private constructor(internal val conn: Connection) : Closeable {
    fun interface CursorFactory {
        fun newCursor(db: SQLiteDatabase, driver: SQLiteCursorDriver, editTable: String?, query: SQLiteQuery): Cursor
    }

    fun rawQueryWithFactory(
        factory: CursorFactory?, sql: String, selectionArgs: Array<String>?, editTable: String?, signal: CancellationSignal?,
    ): Cursor {
        if (signal?.isCanceled == true) throw OperationCanceledException()
        val query = SQLiteQuery(this, sql, signal)
        selectionArgs?.forEachIndexed { i, a -> query.bindString(i + 1, a) }
        val driver = object : SQLiteCursorDriver {}
        return factory?.newCursor(this, driver, editTable, query) ?: SQLiteCursor(driver, editTable, query)
    }

    fun rawQuery(sql: String, selectionArgs: Array<String>?): Cursor = rawQueryWithFactory(null, sql, selectionArgs, null, null)

    fun compileStatement(sql: String): SQLiteStatement = SQLiteStatement(this, sql)

    fun execSQL(sql: String) = synchronized(this) {
        try { conn.createStatement().use { it.execute(sql) } } catch (e: SQLException) { throw translate(e) }
        Unit
    }

    val isOpen: Boolean get() = !conn.isClosed

    override fun close() = runCatching { conn.close() }.let { }

    companion object {
        const val OPEN_READWRITE = 0x00000000
        const val OPEN_READONLY = 0x00000001
        const val NO_LOCALIZED_COLLATORS = 0x00000010
        const val CREATE_IF_NECESSARY = 0x10000000
        const val ENABLE_WRITE_AHEAD_LOGGING = 0x20000000

        @JvmStatic
        fun openDatabase(path: String, factory: CursorFactory?, flags: Int, errorHandler: DatabaseErrorHandler?): SQLiteDatabase {
            val cfg = SQLiteConfig()
            // Like Android, never change the journal mode or checkpoint a database an app owns.
            if (flags and OPEN_READONLY != 0) cfg.setReadOnly(true)
            if (flags and CREATE_IF_NECESSARY == 0) cfg.resetOpenMode(SQLiteOpenMode.CREATE)
            cfg.setBusyTimeout(2000)
            return try {
                SQLiteDatabase(cfg.createConnection("jdbc:sqlite:$path"))
            } catch (e: SQLException) {
                throw translate(e)
            }
        }
    }
}

interface SQLiteCursorDriver

/** Collects bound arguments; applied to the JDBC statement when it runs. */
abstract class SQLiteProgram(internal val db: SQLiteDatabase, internal val sql: String) : Closeable {
    internal val args = sortedMapOf<Int, Any?>()
    fun bindNull(index: Int) { args[index] = null }
    fun bindLong(index: Int, value: Long) { args[index] = value }
    fun bindDouble(index: Int, value: Double) { args[index] = value }
    fun bindString(index: Int, value: String) { args[index] = value }
    fun bindBlob(index: Int, value: ByteArray) { args[index] = value }
    fun clearBindings() = args.clear()

    internal fun prepare(): PreparedStatement = db.conn.prepareStatement(sql).also { st ->
        args.forEach { (i, v) ->
            when (v) {
                null -> st.setNull(i, java.sql.Types.NULL)
                is Long -> st.setLong(i, v)
                is Double -> st.setDouble(i, v)
                is ByteArray -> st.setBytes(i, v)
                else -> st.setString(i, v.toString())
            }
        }
    }

    override fun close() {}
}

class SQLiteQuery internal constructor(db: SQLiteDatabase, sql: String, internal val signal: CancellationSignal?) : SQLiteProgram(db, sql)

class SQLiteStatement internal constructor(db: SQLiteDatabase, sql: String) : SQLiteProgram(db, sql) {
    fun executeUpdateDelete(): Int = synchronized(db) {
        try { prepare().use { it.executeUpdate() } } catch (e: SQLException) { throw translate(e) }
    }

    fun executeInsert(): Long = synchronized(db) {
        try {
            prepare().use { it.executeUpdate() }
            db.conn.createStatement().use { s -> s.executeQuery("SELECT last_insert_rowid()").use { if (it.next()) it.getLong(1) else -1 } }
        } catch (e: SQLException) { throw translate(e) }
    }

    fun execute() = synchronized(db) {
        try { prepare().use { it.execute() } } catch (e: SQLException) { throw translate(e) }
        Unit
    }
}

/** Forward-only cursor over a JDBC result set; runs the query on first use. */
open class SQLiteCursor(driver: SQLiteCursorDriver, editTable: String?, private val query: SQLiteQuery) : Cursor {
    private var st: PreparedStatement? = null
    private var rs: ResultSet? = null
    private var started = false
    private var onRow = false

    private fun <T> guard(block: () -> T): T = try { block() } catch (e: SQLException) { throw translate(e, query.signal) }

    private fun results(): ResultSet = rs ?: guard {
        val s = query.prepare().also { st = it }
        query.signal?.setOnCancelListener { runCatching { s.cancel() } }
        if (query.signal?.isCanceled == true) throw OperationCanceledException()
        s.executeQuery().also { rs = it }
    }

    override fun getColumnCount(): Int = guard { results().metaData.columnCount }
    override fun getColumnNames(): Array<String> =
        guard { results().metaData.let { m -> Array(m.columnCount) { m.getColumnLabel(it + 1) } } }

    override fun moveToNext(): Boolean = guard {
        val r = results()
        started = true
        onRow = r.next()
        onRow
    }

    override fun moveToFirst(): Boolean = if (!started) moveToNext() else onRow

    private fun value(column: Int): Any? = guard { results().getObject(column + 1) }

    override fun getType(column: Int): Int = when (value(column)) {
        null -> Cursor.FIELD_TYPE_NULL
        is Int, is Long, is Short, is Byte -> Cursor.FIELD_TYPE_INTEGER
        is Double, is Float -> Cursor.FIELD_TYPE_FLOAT
        is ByteArray -> Cursor.FIELD_TYPE_BLOB
        else -> Cursor.FIELD_TYPE_STRING
    }

    override fun isNull(column: Int): Boolean = value(column) == null
    override fun getLong(column: Int): Long = guard { results().getLong(column + 1) }
    override fun getInt(column: Int): Int = guard { results().getInt(column + 1) }
    override fun getDouble(column: Int): Double = guard { results().getDouble(column + 1) }
    override fun getString(column: Int): String? = guard {
        when (val v = results().getObject(column + 1)) {
            null -> null
            is ByteArray -> String(v)
            else -> results().getString(column + 1)
        }
    }
    override fun getBlob(column: Int): ByteArray? = guard {
        when (val v = results().getObject(column + 1)) {
            null -> null
            is ByteArray -> v
            else -> v.toString().toByteArray()
        }
    }

    override fun close() {
        query.signal?.setOnCancelListener(null)
        runCatching { rs?.close() }
        runCatching { st?.close() }
    }
}
