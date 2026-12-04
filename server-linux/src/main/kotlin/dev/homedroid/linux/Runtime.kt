package dev.homedroid.linux

import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** getSystemService for the Linux stand-ins. */
object LinuxServices {
    private val services = ConcurrentHashMap<Class<*>, Any>()
    fun get(cls: Class<*>): Any? = services.computeIfAbsent(cls) {
        when (cls) {
            android.app.ActivityManager::class.java -> android.app.ActivityManager()
            android.app.NotificationManager::class.java -> android.app.NotificationManager()
            android.os.PowerManager::class.java -> android.os.PowerManager()
            android.net.ConnectivityManager::class.java -> android.net.ConnectivityManager()
            android.net.wifi.WifiManager::class.java -> android.net.wifi.WifiManager()
            android.net.nsd.NsdManager::class.java -> android.net.nsd.NsdManager()
            android.hardware.camera2.CameraManager::class.java -> android.hardware.camera2.CameraManager()
            else -> throw UnsupportedOperationException("No Linux stand-in for system service ${cls.name}")
        }
    }
    fun byName(name: String): Any? = when (name) {
        "activity" -> get(android.app.ActivityManager::class.java)
        "power" -> get(android.os.PowerManager::class.java)
        "connectivity" -> get(android.net.ConnectivityManager::class.java)
        "wifi" -> get(android.net.wifi.WifiManager::class.java)
        "notification" -> get(android.app.NotificationManager::class.java)
        else -> null
    }
}

/**
 * Runs Android Services in-process: the first start creates the instance and calls onCreate,
 * every start calls onStartCommand, stop calls onDestroy. All on the main looper, in order.
 */
object ServiceHost {
    private val running = ConcurrentHashMap<String, Service>()
    private var startId = 0
    private val main get() = Looper.getMainLooper().executor

    private fun <T> onMain(block: () -> T): T =
        if (Thread.currentThread().name == "main") block() else main.submit(Callable { block() }).get(60, TimeUnit.SECONDS)

    fun start(intent: Intent): ComponentName? {
        val name = intent.component?.className ?: return null
        main.execute {
            try {
                val service = running[name] ?: (Class.forName(name).getDeclaredConstructor().newInstance() as Service).also {
                    running[name] = it
                    it.onCreate()
                }
                service.onStartCommand(intent, 0, ++startId)
            } catch (e: Throwable) {
                System.err.println("service $name failed: ${e.stackTraceToString()}")
            }
        }
        return intent.component
    }

    fun stop(intent: Intent): Boolean {
        val name = intent.component?.className ?: return false
        return onMain { running.remove(name)?.let { runCatching { it.onDestroy() }; true } ?: false }
    }

    fun stopInstance(s: Service) { main.execute { running.entries.removeIf { it.value === s }; runCatching { s.onDestroy() } } }

    fun stopAll() = onMain {
        for (name in running.keys.toList()) running.remove(name)?.let { s ->
            try { s.onDestroy() } catch (e: Throwable) { System.err.println("stopping $name: $e") }
        }
    }
}

/** Notifications go to the log (journalctl -u homedroid). Repeats of the same text are dropped. */
object Notifications {
    private val last = ConcurrentHashMap<Int, String>()
    fun show(id: Int, n: android.app.Notification) {
        val line = listOfNotNull(n.title, n.text).joinToString(": ")
        if (line.isNotEmpty() && last.put(id, line) != line) println("[notification] $line")
    }
}

/** Battery from /sys/class/power_supply, for laptops and old netbooks running as servers. */
object Battery {
    fun intent(): Intent? {
        val bat = File("/sys/class/power_supply").listFiles()?.firstOrNull {
            runCatching { File(it, "type").readText().trim() == "Battery" }.getOrDefault(false)
        } ?: return null
        val capacity = runCatching { File(bat, "capacity").readText().trim().toInt() }.getOrDefault(-1)
        val status = runCatching { File(bat, "status").readText().trim() }.getOrDefault("")
        val temp = runCatching { File(bat, "temp").readText().trim().toInt() }.getOrDefault(0)
        return Intent(Intent.ACTION_BATTERY_CHANGED)
            .putExtra(android.os.BatteryManager.EXTRA_LEVEL, capacity)
            .putExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
            .putExtra(android.os.BatteryManager.EXTRA_PLUGGED, if (status == "Discharging") 0 else 1)
            .putExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, temp)
    }
}

/** Android-style thermal status from the hottest thermal zone. */
object Thermal {
    fun hottestC(): Double? = File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }
        ?.mapNotNull { runCatching { File(it, "temp").readText().trim().toDouble() / 1000 }.getOrNull() }
        ?.maxOrNull()

    fun status(): Int {
        val c = hottestC() ?: return android.os.PowerManager.THERMAL_STATUS_NONE
        return when {
            c >= 100 -> android.os.PowerManager.THERMAL_STATUS_CRITICAL
            c >= 90 -> android.os.PowerManager.THERMAL_STATUS_SEVERE
            c >= 80 -> android.os.PowerManager.THERMAL_STATUS_MODERATE
            c >= 70 -> android.os.PowerManager.THERMAL_STATUS_LIGHT
            else -> android.os.PowerManager.THERMAL_STATUS_NONE
        }
    }
}
