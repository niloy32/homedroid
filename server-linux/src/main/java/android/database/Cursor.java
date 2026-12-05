package android.database;

import java.io.Closeable;

/**
 * Android's Cursor, as much as the Databases page uses. Java, like Android's, so getString
 * and friends return platform types that upstream Kotlin may treat as non-null.
 */
public interface Cursor extends Closeable {
    int FIELD_TYPE_NULL = 0;
    int FIELD_TYPE_INTEGER = 1;
    int FIELD_TYPE_FLOAT = 2;
    int FIELD_TYPE_STRING = 3;
    int FIELD_TYPE_BLOB = 4;

    int getColumnCount();
    String[] getColumnNames();
    boolean moveToNext();
    boolean moveToFirst();
    int getType(int column);
    boolean isNull(int column);
    long getLong(int column);
    int getInt(int column);
    double getDouble(int column);
    String getString(int column);
    byte[] getBlob(int column);
    @Override void close();
}
