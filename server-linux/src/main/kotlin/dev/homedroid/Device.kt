package dev.homedroid

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Linux version of upstream Device.kt (excluded in excluded-upstream.txt; keep the public API
 * in step with it). Differences: addresses skip Docker/VM bridges and put HOMEDROID_HOST_IP
 * first (the machine's LAN address when running in a container), and the temperature is the
 * CPU package sensor when there is no battery sensor.
 */
class Device(ctx: Context) {
    val batteryPercent: Int
    val batteryTempC: Float
    val charging: Boolean
    val ramFreeMb: Long
    val ramTotalMb: Long
    val storageFreeMb: Long
    val storageTotalMb: Long
    val ips: List<String> = localIps()
    val uptimeS = SystemClock.elapsedRealtime() / 1000
    val model = "${Build.MANUFACTURER} ${Build.MODEL}"
    val android = Build.VERSION.RELEASE

    init {
        val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        batteryPercent = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val battTemp = (b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        batteryTempC = if (battTemp > 0f) battTemp else (cpuPackageTempC() ?: 0f)
        charging = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val mem = ActivityManager.MemoryInfo()
        ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(mem)
        ramFreeMb = mem.availMem shr 20
        ramTotalMb = mem.totalMem shr 20
        storageFreeMb = ctx.filesDir.freeSpace shr 20
        storageTotalMb = ctx.filesDir.totalSpace shr 20
    }

    // A PC's CPU runs hotter than a phone battery; warn at the CPU's own "hot" range.
    val hot get() = if (batteryPercent < 0) batteryTempC >= 90f else batteryTempC >= 45f

    companion object {
        /** Interfaces that are not a way to reach this machine from the network. */
        private val VIRTUAL = Regex("^(docker\\d*|br-.*|veth.*|virbr.*|vnet.*|cni.*|flannel.*|kube.*|lxc.*|lxd.*|podman.*|zt.*)$")

        /** VPN tunnels: still listed, but after the LAN (cluster peers use the first address). */
        private val TUNNEL = Regex("^(tun.*|tap.*|wg.*|nordlynx|tailscale.*|proton.*|mullvad.*|ppp.*|utun.*)$")
        /** Wired and Wi-Fi adapters: the way other devices at home reach this machine. */
        private val PHYSICAL = Regex("^(en.*|eth.*|wl.*|ww.*)$")

        fun localIps(): List<String> {
            val found = try {
                NetworkInterface.getNetworkInterfaces().toList()
                    .filter { it.isUp && !it.isLoopback && !VIRTUAL.matches(it.name) }
                    .sortedBy { n -> when { PHYSICAL.matches(n.name) -> 0; TUNNEL.matches(n.name) -> 2; else -> 1 } }
                    .flatMap { n -> n.inetAddresses.toList().filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress } }
            } catch (_: Exception) {
                emptyList()
            }
            // In a container with mapped ports the host's address is unknown from inside:
            // the compose file passes it, and it goes first (cluster peers use the first one).
            val host = System.getenv("HOMEDROID_HOST_IP")?.split(',', ' ')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            val inContainer = File("/.dockerenv").exists()
            return (host + if (inContainer && host.isNotEmpty()) found.filterNot { it.startsWith("172.") } else found).distinct()
        }

        /** CPU package temperature from hwmon (coretemp, k10temp, zenpower) or thermal zones. */
        fun cpuPackageTempC(): Float? {
            fun read(f: File) = f.readText().trim().toDoubleOrNull()?.let { if (it > 1000) it / 1000 else it }?.takeIf { it in 5.0..130.0 }
            val hwmon = File("/sys/class/hwmon").listFiles().orEmpty().mapNotNull { h ->
                runCatching {
                    val name = File(h, "name").readText().trim()
                    if (name !in setOf("coretemp", "k10temp", "zenpower", "cpu_thermal", "soc_thermal")) return@runCatching null
                    h.listFiles().orEmpty().filter { it.name.matches(Regex("temp\\d+_input")) }.mapNotNull(::read).maxOrNull()
                }.getOrNull()
            }
            val zones = File("/sys/class/thermal").listFiles().orEmpty().filter { it.name.startsWith("thermal_zone") }.mapNotNull { z ->
                runCatching {
                    val type = File(z, "type").readText().trim().lowercase()
                    if (listOf("x86_pkg", "cpu", "soc", "tcpu", "k10").none { it in type }) null else read(File(z, "temp"))
                }.getOrNull()
            }
            return (hwmon + zones).maxOrNull()?.let { Math.round(it * 10) / 10f }
        }
    }
}
