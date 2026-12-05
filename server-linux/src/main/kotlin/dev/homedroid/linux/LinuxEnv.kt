package dev.homedroid.linux

import android.content.Context
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties

/**
 * Where the server lives on this machine. Defaults to ~/.local/share/homedroid; set
 * HOMEDROID_HOME to move it (the systemd unit uses /var/lib/homedroid).
 *
 *   $HOMEDROID_HOME/files     the phone's filesDir: settings, Alpine, apps, home folder
 *   $HOMEDROID_HOME/cache     the phone's cacheDir
 *   $HOMEDROID_HOME/native/<abi>/lib<name>.so   bundled daemons (sshd, proot, caddy...)
 */
object LinuxEnv {
    val home: File = File(System.getenv("HOMEDROID_HOME") ?: "${System.getProperty("user.home")}/.local/share/homedroid").absoluteFile
    val filesDir: File get() = File(home, "files").also { it.mkdirs() }
    val cacheDir: File get() = File(home, "cache").also { it.mkdirs() }
    val prefsDir: File get() = File(home, "shared_prefs").also { if (it.mkdirs()) private0700(it) }

    /** Android ABI folder name, which upstream maps to an Alpine architecture. */
    val abi: String = when (System.getProperty("os.arch")) {
        "amd64", "x86_64" -> "x86_64"
        "aarch64", "arm64" -> "arm64"
        else -> System.getProperty("os.arch")
    }
    val nativeDir: File get() = File(home, "native/$abi").also { it.mkdirs() }

    val startedAt = System.currentTimeMillis()

    private val version: Properties = Properties().apply {
        LinuxEnv::class.java.getResourceAsStream("/homedroid-version.properties")?.use(::load)
    }
    val versionName: String get() = (version.getProperty("versionName") ?: "dev") + "-linux"
    val versionCode: Long get() = version.getProperty("versionCode")?.toLongOrNull() ?: 0

    val hostname: String = runCatching { File("/etc/hostname").readText().trim() }.getOrNull()?.ifEmpty { null } ?: "linux"
    val osRelease: String = runCatching {
        File("/etc/os-release").readLines().firstOrNull { it.startsWith("PRETTY_NAME=") }?.substringAfter('=')?.trim('"')
    }.getOrNull() ?: System.getProperty("os.version")

    /** The single application Context every upstream class receives. */
    val app: Context by lazy { object : Context() {} }

    /** Port of the default web site (HOMEDROID_WEB_PORT; libcaddy.so moves it off 8080). */
    val webPort: Int = System.getenv("HOMEDROID_WEB_PORT")?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 8080

    fun asset(name: String): InputStream {
        val s = LinuxEnv::class.java.getResourceAsStream("/assets/$name") ?: throw FileNotFoundException("asset $name")
        if (name != "dashboard.html") return s
        // The Linux overlay script reads the web port from this placeholder.
        val html = s.use { it.readBytes().toString(Charsets.UTF_8) }.replace("__HOMEDROID_WEB_PORT__", webPort.toString())
        return html.toByteArray(Charsets.UTF_8).inputStream()
    }

    fun assetList(path: String): Array<String> {
        val url = LinuxEnv::class.java.getResource("/assets/$path") ?: return emptyArray()
        return if (url.protocol == "file") File(url.toURI()).list() ?: emptyArray() else emptyArray()
    }

    fun uptimeMs(): Long = runCatching { (File("/proc/uptime").readText().substringBefore(' ').toDouble() * 1000).toLong() }
        .getOrDefault(System.currentTimeMillis() - startedAt)

    /** /proc/meminfo in kB. */
    fun meminfo(): Map<String, Long> = runCatching {
        File("/proc/meminfo").readLines().associate { line ->
            line.substringBefore(':') to (line.substringAfter(':').trim().substringBefore(' ').toLongOrNull() ?: 0L)
        }
    }.getOrDefault(emptyMap())

    fun private0700(dir: File) = runCatching { Files.setPosixFilePermissions(dir.toPath(), PosixFilePermissions.fromString("rwx------")) }
    fun private0600(file: File) = runCatching { Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------")) }
}
