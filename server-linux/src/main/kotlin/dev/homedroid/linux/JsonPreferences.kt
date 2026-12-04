package dev.homedroid.linux

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** SharedPreferences kept as one JSON file per name in $HOMEDROID_HOME/shared_prefs (0600). */
class JsonPreferences private constructor(private val file: File) : SharedPreferences {
    private val map = HashMap<String, Any?>()

    init {
        if (file.canRead()) runCatching {
            val o = JSONObject(file.readText())
            for (k in o.keys()) map[k] = when (val v = o.get(k)) {
                is JSONArray -> (0 until v.length()).map { v.getString(it) }.toSet()
                is JSONObject -> v.optString("long").toLongOrNull() ?: v.optString("float").toFloatOrNull()
                JSONObject.NULL -> null
                else -> v
            }
        }
    }

    @Synchronized private fun save() {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, when (v) {
            is Set<*> -> JSONArray(v.toList())
            is Long -> JSONObject().put("long", v.toString())
            is Float -> JSONObject().put("float", v.toString())
            null -> JSONObject.NULL
            else -> v
        })
        val tmp = File(file.path + ".tmp")
        tmp.writeText(o.toString(1))
        LinuxEnv.private0600(tmp)
        tmp.renameTo(file)
    }

    @Synchronized override fun getString(key: String, def: String?) = map[key] as? String ?: def
    @Suppress("UNCHECKED_CAST")
    @Synchronized override fun getStringSet(key: String, def: Set<String>?) = map[key] as? Set<String> ?: def
    @Synchronized override fun getInt(key: String, def: Int) = (map[key] as? Number)?.toInt() ?: def
    @Synchronized override fun getLong(key: String, def: Long) = (map[key] as? Number)?.toLong() ?: def
    @Synchronized override fun getFloat(key: String, def: Float) = (map[key] as? Number)?.toFloat() ?: def
    @Synchronized override fun getBoolean(key: String, def: Boolean) = map[key] as? Boolean ?: def
    @Synchronized override fun contains(key: String) = map.containsKey(key)
    override val all: Map<String, *> @Synchronized get() = HashMap(map)

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val changes = LinkedHashMap<String, Any?>()
        private val removed = LinkedHashSet<String>()
        private var clear = false
        override fun putString(key: String, value: String?) = apply { changes[key] = value; removed.remove(key) }
        override fun putStringSet(key: String, value: Set<String>?) = apply { changes[key] = value?.toSet(); removed.remove(key) }
        override fun putInt(key: String, value: Int) = apply { changes[key] = value; removed.remove(key) }
        override fun putLong(key: String, value: Long) = apply { changes[key] = value; removed.remove(key) }
        override fun putFloat(key: String, value: Float) = apply { changes[key] = value; removed.remove(key) }
        override fun putBoolean(key: String, value: Boolean) = apply { changes[key] = value; removed.remove(key) }
        override fun remove(key: String) = apply { removed.add(key); changes.remove(key) }
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean {
            synchronized(this@JsonPreferences) {
                if (clear) map.clear()
                removed.forEach(map::remove)
                for ((k, v) in changes) if (v == null) map.remove(k) else map[k] = v
                save()
            }
            return true
        }
        override fun apply() { commit() }
    }

    companion object {
        private val open = ConcurrentHashMap<String, JsonPreferences>()
        fun get(name: String): JsonPreferences = open.computeIfAbsent(name) { JsonPreferences(File(LinuxEnv.prefsDir, "$it.json")) }
    }
}
