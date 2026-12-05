// Android's SQLite API, as much of it as the Databases page uses, on sqlite-jdbc.
// Cursor itself is Java (src/main/java/android/database/Cursor.java), as on Android.
package android.database

import android.database.sqlite.SQLiteDatabase

fun interface DatabaseErrorHandler {
    fun onCorruption(db: SQLiteDatabase)
}
