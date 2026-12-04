package android.content

import dev.homedroid.linux.LinuxEnv
import dev.homedroid.linux.LinuxServices
import dev.homedroid.linux.JsonPreferences
import java.io.File
import java.io.InputStream

/**
 * Linux stand-in for android.content.Context. Every Context shares one environment
 * ([LinuxEnv]): the data folder, the bundled assets and the system-service stand-ins.
 */
open class Context {
    open val applicationContext: Context get() = LinuxEnv.app
    open val filesDir: File get() = LinuxEnv.filesDir
    open val cacheDir: File get() = LinuxEnv.cacheDir
    open val dataDir: File get() = LinuxEnv.home
    open val noBackupFilesDir: File get() = LinuxEnv.filesDir
    open val packageName: String get() = "dev.homedroid"
    open val assets: AssetManager get() = AssetManager
    open val packageManager: android.content.pm.PackageManager get() = android.content.pm.PackageManager
    open val applicationInfo: android.content.pm.ApplicationInfo get() = android.content.pm.ApplicationInfo
    open val resources: android.content.res.Resources get() = android.content.res.Resources

    open fun getExternalFilesDirs(type: String?): Array<File?> = arrayOf(LinuxEnv.filesDir)
    open fun getExternalFilesDir(type: String?): File? = LinuxEnv.filesDir
    open fun getSharedPreferences(name: String, mode: Int): SharedPreferences = JsonPreferences.get(name)

    @Suppress("UNCHECKED_CAST")
    open fun <T> getSystemService(cls: Class<T>): T = LinuxServices.get(cls) as T
    open fun getSystemService(name: String): Any? = LinuxServices.byName(name)

    open fun startForegroundService(intent: Intent): ComponentName? = dev.homedroid.linux.ServiceHost.start(intent)
    open fun startService(intent: Intent): ComponentName? = dev.homedroid.linux.ServiceHost.start(intent)
    open fun stopService(intent: Intent): Boolean = dev.homedroid.linux.ServiceHost.stop(intent)
    open fun startActivity(intent: Intent) {}
    open fun sendBroadcast(intent: Intent) {}

    /** No sticky broadcasts on Linux: battery and the like come from /sys instead. */
    open fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter): Intent? =
        if (filter.actions.contains(Intent.ACTION_BATTERY_CHANGED)) dev.homedroid.linux.Battery.intent() else null
    open fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter, flags: Int): Intent? = registerReceiver(receiver, filter)
    open fun unregisterReceiver(receiver: BroadcastReceiver) {}

    open fun checkSelfPermission(permission: String): Int = android.content.pm.PackageManager.PERMISSION_DENIED
    open fun getString(id: Int): String = android.content.res.Resources.getString(id)
    open fun getString(id: Int, vararg args: Any?): String = android.content.res.Resources.getString(id, *args)

    companion object {
        const val MODE_PRIVATE = 0
        const val RECEIVER_EXPORTED = 2
        const val RECEIVER_NOT_EXPORTED = 4
        const val ACTIVITY_SERVICE = "activity"
        const val POWER_SERVICE = "power"
        const val CONNECTIVITY_SERVICE = "connectivity"
        const val WIFI_SERVICE = "wifi"
        const val NOTIFICATION_SERVICE = "notification"
    }
}

open class ContextWrapper(private val base: Context?) : Context()

class ComponentName(val packageName: String, val className: String) {
    constructor(ctx: Context, cls: Class<*>) : this(ctx.packageName, cls.name)
}

object AssetManager {
    fun open(name: String): InputStream = LinuxEnv.asset(name)
    fun list(path: String): Array<String> = LinuxEnv.assetList(path)
}

open class Intent() {
    var action: String? = null
        private set
    var component: ComponentName? = null
        private set
    var data: android.net.Uri? = null
    var flags: Int = 0
        private set
    private val extras = HashMap<String, Any?>()

    constructor(ctx: Context, cls: Class<*>) : this() { component = ComponentName(ctx, cls) }
    constructor(action: String?) : this() { this.action = action }
    constructor(action: String?, uri: android.net.Uri?) : this() { this.action = action; data = uri }

    fun setAction(a: String?): Intent = apply { action = a }
    fun setClass(ctx: Context, cls: Class<*>): Intent = apply { component = ComponentName(ctx, cls) }
    fun setPackage(p: String?): Intent = this
    fun addFlags(f: Int): Intent = apply { flags = flags or f }
    fun setFlags(f: Int): Intent = apply { flags = f }

    fun putExtra(name: String, value: String?): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: Boolean): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: Int): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: Long): Intent = apply { extras[name] = value }
    fun putStringArrayListExtra(name: String, value: ArrayList<String>?): Intent = apply { extras[name] = value }

    fun hasExtra(name: String) = extras.containsKey(name)
    fun getStringExtra(name: String): String? = extras[name] as? String
    fun getBooleanExtra(name: String, def: Boolean): Boolean = extras[name] as? Boolean ?: def
    fun getIntExtra(name: String, def: Int): Int = extras[name] as? Int ?: def
    fun getLongExtra(name: String, def: Long): Long = extras[name] as? Long ?: def
    @Suppress("UNCHECKED_CAST")
    fun getStringArrayListExtra(name: String): ArrayList<String>? = extras[name] as? ArrayList<String>

    companion object {
        const val ACTION_BATTERY_CHANGED = "android.intent.action.BATTERY_CHANGED"
        const val ACTION_POWER_CONNECTED = "android.intent.action.ACTION_POWER_CONNECTED"
        const val ACTION_POWER_DISCONNECTED = "android.intent.action.ACTION_POWER_DISCONNECTED"
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val ACTION_BOOT_COMPLETED = "android.intent.action.BOOT_COMPLETED"
        const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
        const val FLAG_ACTIVITY_CLEAR_TOP = 0x04000000
    }
}

class IntentFilter() {
    val actions = mutableListOf<String>()
    constructor(action: String) : this() { actions.add(action) }
    fun addAction(action: String) { actions.add(action) }
}

abstract class BroadcastReceiver {
    class PendingResult { fun finish() {} }
    fun goAsync() = PendingResult()
    abstract fun onReceive(context: Context, intent: Intent)
}

interface SharedPreferences {
    fun getString(key: String, def: String?): String?
    fun getStringSet(key: String, def: Set<String>?): Set<String>?
    fun getInt(key: String, def: Int): Int
    fun getLong(key: String, def: Long): Long
    fun getFloat(key: String, def: Float): Float
    fun getBoolean(key: String, def: Boolean): Boolean
    fun contains(key: String): Boolean
    val all: Map<String, *>
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, value: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun commit(): Boolean
        fun apply()
    }
}

class ActivityNotFoundException : RuntimeException()
