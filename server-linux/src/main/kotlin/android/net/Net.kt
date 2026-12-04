package android.net

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.SocketChannel

class Uri private constructor(private val s: String) {
    override fun toString() = s
    val scheme: String? get() = s.substringBefore(':', "").ifEmpty { null }
    val path: String? get() = runCatching { java.net.URI(s).path }.getOrNull()
    companion object {
        @JvmStatic fun parse(s: String) = Uri(s)
        @JvmStatic fun fromFile(f: File) = Uri(f.toURI().toString())
        @JvmStatic fun encode(s: String): String = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    }
}

/** One network: the host's default route. */
class Network internal constructor(val name: String) {
    fun bindSocket(s: java.net.Socket) {}
    fun bindSocket(s: java.net.DatagramSocket) {}
}

class LinkAddress(val address: InetAddress, val prefixLength: Int)
class RouteInfo(val destination: IpPrefix, val gateway: InetAddress?) {
    val isDefaultRoute: Boolean get() = destination.prefixLength == 0
}
class IpPrefix(val address: InetAddress, val prefixLength: Int)

class LinkProperties(
    val interfaceName: String?,
    val linkAddresses: List<LinkAddress>,
    val dnsServers: List<InetAddress>,
    val routes: List<RouteInfo>,
    val domains: String? = null,
)

class NetworkCapabilities(private val wifi: Boolean) {
    fun hasTransport(t: Int) = (t == TRANSPORT_WIFI && wifi) || (t == TRANSPORT_ETHERNET && !wifi)
    fun hasCapability(c: Int) = true
    val transportInfo: Any? get() = null
    companion object {
        const val TRANSPORT_CELLULAR = 0
        const val TRANSPORT_WIFI = 1
        const val TRANSPORT_ETHERNET = 3
        const val NET_CAPABILITY_INTERNET = 12
    }
}

/** Reads the host's default interface, addresses and DNS servers from /proc and /etc. */
class ConnectivityManager {
    val activeNetwork: Network? get() = defaultInterface()?.let { Network(it) }
    val allNetworks: Array<Network> get() = activeNetwork?.let { arrayOf(it) } ?: emptyArray()

    fun getLinkProperties(n: Network): LinkProperties? {
        val nif = NetworkInterface.getByName(n.name) ?: return null
        val addrs = nif.interfaceAddresses.map { LinkAddress(it.address, it.networkPrefixLength.toInt()) }
        val dns = File("/etc/resolv.conf").takeIf { it.canRead() }?.readLines().orEmpty()
            .mapNotNull { Regex("""^\s*nameserver\s+(\S+)""").find(it)?.groupValues?.get(1) }
            .mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
        val gw = defaultGateway()
        val routes = listOf(RouteInfo(IpPrefix(InetAddress.getByName("0.0.0.0"), 0), gw))
        return LinkProperties(n.name, addrs, dns, routes)
    }

    fun getNetworkCapabilities(n: Network): NetworkCapabilities =
        NetworkCapabilities(File("/sys/class/net/${n.name}/wireless").exists())

    fun bindProcessToNetwork(n: Network?) = true

    private fun routes(): List<List<String>> = File("/proc/net/route").takeIf { it.canRead() }
        ?.readLines()?.drop(1)?.map { it.trim().split(Regex("\\s+")) }.orEmpty()

    private fun defaultInterface(): String? =
        routes().firstOrNull { it.size > 2 && it[1] == "00000000" }?.get(0)
            ?: NetworkInterface.networkInterfaces().toList()
                .firstOrNull { it.isUp && !it.isLoopback && it.inetAddresses.toList().any { a -> a is Inet4Address } }?.name

    private fun defaultGateway(): InetAddress? = routes().firstOrNull { it.size > 2 && it[1] == "00000000" }?.get(2)?.let { hex ->
        val v = hex.toLong(16)
        InetAddress.getByAddress(byteArrayOf((v and 0xff).toByte(), (v shr 8 and 0xff).toByte(), (v shr 16 and 0xff).toByte(), (v shr 24 and 0xff).toByte()))
    }

    companion object {
        const val TYPE_WIFI = 1
    }
}

object TrafficStats {
    private fun total(column: Int): Long = File("/proc/net/dev").takeIf { it.canRead() }?.readLines()?.drop(2)
        ?.map { it.substringAfter(':').trim().split(Regex("\\s+")) }
        ?.filter { it.size > column }
        ?.sumOf { it[column].toLongOrNull() ?: 0L } ?: -1L
    @JvmStatic fun getTotalRxBytes(): Long = total(0)
    @JvmStatic fun getTotalTxBytes(): Long = total(8)
}

/** Unix domain socket client, as Android's LocalSocket (filesystem namespace only). */
class LocalSocketAddress(val name: String, val namespace: Namespace = Namespace.ABSTRACT) {
    enum class Namespace { ABSTRACT, RESERVED, FILESYSTEM }
}

class LocalSocket : AutoCloseable {
    private var ch: SocketChannel? = null
    var soTimeout: Int = 0
    fun connect(addr: LocalSocketAddress) {
        ch = SocketChannel.open(StandardProtocolFamily.UNIX).apply { connect(UnixDomainSocketAddress.of(addr.name)) }
    }
    fun connect(addr: LocalSocketAddress, timeout: Int) = connect(addr)
    val inputStream: InputStream get() = Channels.newInputStream(ch!!)
    val outputStream: OutputStream get() = Channels.newOutputStream(ch!!)
    fun shutdownOutput() { ch?.shutdownOutput() }
    override fun close() { ch?.close() }
}
