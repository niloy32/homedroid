package android.net.wifi

/** No Wi-Fi radio to keep awake on a PC: locks are no-ops. */
class WifiManager {
    val isWifiEnabled: Boolean get() = true
    val connectionInfo: WifiInfo? get() = null
    fun createWifiLock(mode: Int, tag: String) = WifiLock()
    fun createMulticastLock(tag: String) = MulticastLock()

    open class Lock {
        var isHeld = false
            private set
        fun setReferenceCounted(v: Boolean) {}
        fun acquire() { isHeld = true }
        fun release() { isHeld = false }
    }
    class WifiLock : Lock()
    class MulticastLock : Lock()

    companion object {
        const val WIFI_MODE_FULL_HIGH_PERF = 3
        const val WIFI_MODE_FULL_LOW_LATENCY = 4
    }
}

class WifiInfo {
    val ssid: String? get() = null
    val rssi: Int get() = 0
    val linkSpeed: Int get() = 0
    val frequency: Int get() = 0
}
