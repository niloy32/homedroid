// Linux stand-ins for upstream classes that drive phone hardware or Android-only services.
// Each keeps the upstream API the server calls and reports the feature as unavailable.
// Upstream originals are listed in excluded-upstream.txt.
@file:Suppress("unused", "UNUSED_PARAMETER")

package dev.homedroid

import android.app.Service
import android.content.Context
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val PHONE_ONLY = "Not available in Homedroid for Linux: this feature needs an Android phone"

/** IPCam: never armed on Linux, so the dashboard shows "needs phone setup". */
class CameraService : Service() {
    companion object {
        @Volatile var instance: CameraService? = null
        fun arm(ctx: Context) = null
        fun stop(ctx: Context) = false
        fun directory(ctx: Context) = File(ctx.filesDir, "camera").apply { mkdirs() }
        fun cameras(ctx: Context): List<JSONObject> = emptyList()
    }
    override fun onBind(intent: android.content.Intent?): IBinder? = null
    fun request(action: String, body: JSONObject = JSONObject()): Response = Response.error(409, PHONE_ONLY)
    fun audio(after: Long): JSONObject = JSONObject().put("chunks", JSONArray())
    fun nextFrame(after: Long): Pair<Long, ByteArray>? = null
}

class DesktopWebcamService : Service() {
    companion object {
        @Volatile var instance: DesktopWebcamService? = null
        fun arm(ctx: Context) {}
        fun stop(ctx: Context) {}
        fun cameras(ctx: Context): JSONArray = JSONArray()
    }
    override fun onBind(intent: android.content.Intent?): IBinder? = null
    fun revoke(computer: String) {}
    fun stopStream() {}
    fun stream(computer: String, query: Map<String, String>, authorized: () -> Boolean): Response = Response.error(409, PHONE_ONLY)
    fun control(computer: String, body: JSONObject): Response = Response.error(409, PHONE_ONLY)
}

/** Dock mode opens a phone screen when charging; nothing to do on a PC. */
object DockLauncher {
    fun register(ctx: Context) {}
    fun unregister(ctx: Context) {}
}

/** Cloudflare challenge solver: needs Android's WebView. */
class Solver(private val ctx: Context, private val cfg: Config) {
    val log = LogRing(200)
    @Volatile var lastError: String? = null
    val running get() = false
    fun start() { if (cfg.solverEnabled) lastError = PHONE_ONLY }
    fun stop() {}
}

/** Wi-Fi Direct repeater: Android-only API. */
class WifiRepeater private constructor() {
    fun resume() {}
    fun suspend() {}
    fun setEnabled(on: Boolean): String? = if (on) PHONE_ONLY else null
    fun json(): JSONObject = JSONObject().put("state", "unavailable").put("notice", PHONE_ONLY)
    fun handle(r: Request, seg: List<String>): Response =
        if (r.method == "GET") Response.json(json()) else Response.error(409, PHONE_ONLY)
    companion object {
        private val single = WifiRepeater()
        fun get(ctx: Context): WifiRepeater = single
    }
}

/** The Databases page runs on Android's SQLite; a Linux backend is phase 2 (see docs/linux-port.md). */
class Databases(paths: Paths, files: FileBrowser, apps: Apps, deploys: Deploys, alpine: Alpine) {
    private val msg = "Databases are not available in Homedroid for Linux yet"
    fun handle(r: Request, seg: List<String>): Response = Response.error(501, msg)
    fun handleDocs(r: Request, seg: List<String>): Response = Response.error(501, msg)
    fun close() {}
}

/** Self-update installs APKs; on Linux, update the package or rebuild from git instead. */
object Updater {
    @Volatile var error: String? = null; private set
    private const val HOW = "Update Homedroid for Linux with git pull and install.sh"
    fun json(ctx: Context, refresh: Boolean): JSONObject = JSONObject()
        .put("current", android.content.pm.PackageInfo.versionName).put("available", false).put("notice", HOW)
    fun installLatest(ctx: Context): String? = HOW
    fun installUpload(ctx: Context, r: Request): String? = HOW
}

class Volume(val label: String, val root: File, val removable: Boolean, val appDir: File?, val appDirOnly: Boolean) {
    val free get() = root.freeSpace
}

/**
 * Extra storage: folders listed in $HOMEDROID_HOME/volumes.conf, one "Label=/path" per line
 * (mounted USB disks, a NAS share, a second drive). They show in Files like a phone's SD card.
 */
object Storage {
    fun volumes(ctx: Context): List<Volume> {
        val conf = File(dev.homedroid.linux.LinuxEnv.home, "volumes.conf")
        if (!conf.canRead()) return emptyList()
        return conf.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }.mapNotNull {
            val dir = File(it.substringAfter('=').trim())
            if (!dir.isDirectory) null
            else Volume(it.substringBefore('=').trim(), dir, true, File(dir, "Homedroid").apply { runCatching { mkdirs() } }, false)
        }
    }
    fun hasAccess(ctx: Context): Boolean = true
}

/** Upstream references the launcher activity only to build notification intents. */
class MainActivity : android.app.Activity()

object R {
    object drawable { const val ic_stat = 1 }
    val strings: Map<Int, String> = emptyMap()
}

/** Home-screen widgets don't exist on Linux. */
object StatusWidget {
    fun refresh(ctx: Context) {}
}
