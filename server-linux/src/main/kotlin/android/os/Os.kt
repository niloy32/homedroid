package android.os

import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

object Build {
    @JvmField val MANUFACTURER: String = "Linux"
    @JvmField val MODEL: String = dev.homedroid.linux.LinuxEnv.hostname
    @JvmField val BRAND: String = "Linux"
    @JvmField val DEVICE: String = dev.homedroid.linux.LinuxEnv.hostname
    @JvmField val SUPPORTED_ABIS: Array<String> = arrayOf(dev.homedroid.linux.LinuxEnv.abi)

    object VERSION {
        @JvmField val RELEASE: String = dev.homedroid.linux.LinuxEnv.osRelease
        /** Report the newest API the upstream code checks for, so it takes modern paths. */
        const val SDK_INT: Int = 36
    }

    object VERSION_CODES {
        const val Q = 29; const val R = 30; const val S = 31; const val S_V2 = 32
        const val TIRAMISU = 33; const val UPSIDE_DOWN_CAKE = 34; const val VANILLA_ICE_CREAM = 35; const val BAKLAVA = 36
    }
}

object SystemClock {
    private val start = System.nanoTime()
    /** Like Android: time since boot. Read from /proc/uptime so uptime tiles stay right. */
    fun elapsedRealtime(): Long = dev.homedroid.linux.LinuxEnv.uptimeMs()
    fun uptimeMillis(): Long = (System.nanoTime() - start) / 1_000_000
    fun sleep(ms: Long) = Thread.sleep(ms)
}

/** The "main thread": one daemon thread that runs posted work in order, as Android's does. */
class Looper private constructor(val executor: ScheduledExecutorService) {
    companion object {
        private val main = Looper(Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "main").apply { isDaemon = true } })
        @JvmStatic fun getMainLooper(): Looper = main
        @JvmStatic fun myLooper(): Looper? = main
    }
}

open class Handler(private val looper: Looper = Looper.getMainLooper()) {
    fun post(r: Runnable): Boolean { looper.executor.execute(guard(r)); return true }
    fun postDelayed(r: Runnable, delayMs: Long): Boolean { looper.executor.schedule(guard(r), delayMs, TimeUnit.MILLISECONDS); return true }
    fun removeCallbacks(r: Runnable) {}
    fun removeCallbacksAndMessages(token: Any?) {}
    private fun guard(r: Runnable) = Runnable { try { r.run() } catch (e: Throwable) { System.err.println("main: ${e.stackTraceToString()}") } }
}

class HandlerThread(name: String) : Thread(name) {
    val looper: Looper get() = Looper.getMainLooper()
    fun quitSafely(): Boolean = true
}

interface IBinder

class PowerManager {
    val currentThermalStatus: Int get() = dev.homedroid.linux.Thermal.status()
    val isInteractive: Boolean get() = true
    fun isIgnoringBatteryOptimizations(pkg: String): Boolean = true
    fun newWakeLock(flags: Int, tag: String): WakeLock = WakeLock()

    class WakeLock {
        var isHeld = false
            private set
        fun setReferenceCounted(v: Boolean) {}
        fun acquire() { isHeld = true }
        fun acquire(timeoutMs: Long) { isHeld = true }
        fun release() { isHeld = false }
    }

    companion object {
        const val PARTIAL_WAKE_LOCK = 1
        const val THERMAL_STATUS_NONE = 0
        const val THERMAL_STATUS_LIGHT = 1
        const val THERMAL_STATUS_MODERATE = 2
        const val THERMAL_STATUS_SEVERE = 3
        const val THERMAL_STATUS_CRITICAL = 4
        const val THERMAL_STATUS_EMERGENCY = 5
        const val THERMAL_STATUS_SHUTDOWN = 6
    }
}

object BatteryManager {
    const val EXTRA_LEVEL = "level"
    const val EXTRA_SCALE = "scale"
    const val EXTRA_PLUGGED = "plugged"
    const val EXTRA_TEMPERATURE = "temperature"
    const val EXTRA_STATUS = "status"
}

object Environment {
    @JvmStatic fun getExternalStorageDirectory(): java.io.File = dev.homedroid.linux.LinuxEnv.filesDir
    @JvmStatic fun isExternalStorageManager(): Boolean = false
    const val DIRECTORY_DOWNLOADS = "Download"
}

class Bundle

class CancellationSignal {
    fun interface OnCancelListener { fun onCancel() }
    @Volatile var isCanceled = false
        private set
    @Volatile private var listener: OnCancelListener? = null
    fun cancel() { isCanceled = true; listener?.onCancel() }
    fun setOnCancelListener(l: OnCancelListener?) { listener = l; if (isCanceled) l?.onCancel() }
}

class OperationCanceledException : RuntimeException()
