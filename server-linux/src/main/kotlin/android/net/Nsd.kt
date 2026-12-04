package android.net.nsd

import java.net.InetAddress

/**
 * mDNS service discovery. Not implemented on Linux yet: registration and discovery report
 * failure, so cluster peers are added by address instead of found automatically.
 */
class NsdServiceInfo {
    var serviceName: String = ""
    var serviceType: String = ""
    var host: InetAddress? = null
    var port: Int = 0
    val hostAddresses: List<InetAddress> get() = listOfNotNull(host)
    private val attrs = HashMap<String, ByteArray>()
    val attributes: Map<String, ByteArray> get() = attrs
    fun setAttribute(key: String, value: String?) { if (value == null) attrs.remove(key) else attrs[key] = value.toByteArray() }
    fun removeAttribute(key: String) { attrs.remove(key) }
}

class NsdManager {
    interface RegistrationListener {
        fun onServiceRegistered(info: NsdServiceInfo)
        fun onRegistrationFailed(info: NsdServiceInfo, code: Int)
        fun onServiceUnregistered(info: NsdServiceInfo)
        fun onUnregistrationFailed(info: NsdServiceInfo, code: Int)
    }

    interface DiscoveryListener {
        fun onDiscoveryStarted(type: String)
        fun onDiscoveryStopped(type: String)
        fun onStartDiscoveryFailed(type: String, code: Int)
        fun onStopDiscoveryFailed(type: String, code: Int)
        fun onServiceFound(info: NsdServiceInfo)
        fun onServiceLost(info: NsdServiceInfo)
    }

    interface ResolveListener {
        fun onResolveFailed(info: NsdServiceInfo, code: Int)
        fun onServiceResolved(info: NsdServiceInfo)
    }

    fun registerService(info: NsdServiceInfo, protocol: Int, l: RegistrationListener) =
        l.onRegistrationFailed(info, FAILURE_UNSUPPORTED)
    fun unregisterService(l: RegistrationListener) {}
    fun discoverServices(type: String, protocol: Int, l: DiscoveryListener) =
        l.onStartDiscoveryFailed(type, FAILURE_UNSUPPORTED)
    fun stopServiceDiscovery(l: DiscoveryListener) {}
    fun resolveService(info: NsdServiceInfo, l: ResolveListener) = l.onResolveFailed(info, FAILURE_UNSUPPORTED)

    companion object {
        const val PROTOCOL_DNS_SD = 1
        const val FAILURE_INTERNAL_ERROR = 0
        const val FAILURE_UNSUPPORTED = 4
    }
}
