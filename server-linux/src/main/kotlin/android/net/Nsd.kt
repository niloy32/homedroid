package android.net.nsd

import dev.homedroid.Device
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener

/**
 * mDNS service discovery (Android's NsdManager) on JmDNS: the cluster announces this machine
 * as _homedroid._tcp and finds other Homedroid phones and PCs, and the network scan lists
 * printers, Chromecasts and the like. Needs the host's network (Docker: network_mode host).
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
    internal fun putRaw(key: String, value: ByteArray) { attrs[key] = value }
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

    private val registered = ConcurrentHashMap<RegistrationListener, Pair<ServiceInfo, NsdServiceInfo>>()
    private val browsing = ConcurrentHashMap<DiscoveryListener, Pair<String, ServiceListener>>()

    fun registerService(info: NsdServiceInfo, protocol: Int, l: RegistrationListener) {
        pool.execute {
            try {
                val props = info.attributes.mapValues { String(it.value) }
                val si = ServiceInfo.create(full(info.serviceType), info.serviceName, info.port, 0, 0, props)
                mdns()!!.registerService(si)
                registered[l] = si to info
                l.onServiceRegistered(info)
            } catch (e: Exception) {
                l.onRegistrationFailed(info, FAILURE_INTERNAL_ERROR)
            }
        }
    }

    fun unregisterService(l: RegistrationListener) {
        val (si, info) = registered.remove(l) ?: return
        pool.execute { runCatching { mdns()?.unregisterService(si) }; l.onServiceUnregistered(info) }
    }

    fun discoverServices(type: String, protocol: Int, l: DiscoveryListener) {
        pool.execute {
            val dns = runCatching { mdns() }.getOrNull() ?: return@execute l.onStartDiscoveryFailed(type, FAILURE_INTERNAL_ERROR)
            val sl = object : ServiceListener {
                override fun serviceAdded(e: ServiceEvent) = l.onServiceFound(NsdServiceInfo().apply { serviceName = e.name; serviceType = type })
                override fun serviceRemoved(e: ServiceEvent) = l.onServiceLost(NsdServiceInfo().apply { serviceName = e.name; serviceType = type })
                override fun serviceResolved(e: ServiceEvent) {}
            }
            browsing[l] = full(type) to sl
            dns.addServiceListener(full(type), sl)
            l.onDiscoveryStarted(type)
        }
    }

    fun stopServiceDiscovery(l: DiscoveryListener) {
        val (type, sl) = browsing.remove(l) ?: return
        pool.execute { runCatching { mdns()?.removeServiceListener(type, sl) }; l.onDiscoveryStopped(type.removeSuffix(".local.")) }
    }

    fun resolveService(info: NsdServiceInfo, l: ResolveListener) {
        pool.execute {
            val si = runCatching { mdns()?.getServiceInfo(full(info.serviceType), info.serviceName, 3000) }.getOrNull()
            val addr = si?.inet4Addresses?.firstOrNull() ?: si?.inetAddresses?.firstOrNull()
            if (si == null || addr == null) return@execute l.onResolveFailed(info, FAILURE_INTERNAL_ERROR)
            l.onServiceResolved(NsdServiceInfo().apply {
                serviceName = si.name; serviceType = info.serviceType; host = addr; port = si.port
                si.propertyNames.toList().forEach { k -> si.getPropertyBytes(k)?.let { putRaw(k, it) } }
            })
        }
    }

    companion object {
        const val PROTOCOL_DNS_SD = 1
        const val FAILURE_INTERNAL_ERROR = 0
        const val FAILURE_UNSUPPORTED = 4

        private val pool = Executors.newCachedThreadPool { r -> Thread(r, "mdns").apply { isDaemon = true } }
        @Volatile private var jmdns: JmDNS? = null

        private fun full(type: String) = type.trim('.').let { if (it.endsWith(".local")) "$it." else "$it.local." }

        /** One responder for the process, on the machine's LAN address. */
        @Synchronized private fun mdns(): JmDNS? = jmdns ?: run {
            val addr = Device.localIps().firstOrNull()?.let { InetAddress.getByName(it) } ?: return null
            JmDNS.create(addr, dev.homedroid.linux.LinuxEnv.hostname).also { jmdns = it }
        }

        fun shutdown() = runCatching { jmdns?.close() }
    }
}
