package dev.homedroid.linux

import java.io.File

/**
 * Upstream runs a few Android system tools by absolute path (/system/bin/sh, rm, setsid...).
 * install.sh links them to the host's tools; this only warns about anything missing.
 */
object Preflight {
    val SYSTEM_TOOLS = listOf("sh", "rm", "env", "setsid", "true")
    val NATIVE = listOf("sshd", "proot", "proot-loader", "caddy")

    fun check() {
        val missingTools = SYSTEM_TOOLS.filter { !File("/system/bin/$it").canExecute() }
        if (missingTools.isNotEmpty()) println(
            "WARNING: /system/bin/{${missingTools.joinToString(",")}} missing. Run server-linux/install.sh " +
                "(it links them to /bin) or Alpine apps and SSH will not work."
        )
        val missingNative = NATIVE.filter { !File(LinuxEnv.nativeDir, "lib$it.so").canExecute() }
        if (missingNative.isNotEmpty()) println(
            "WARNING: missing ${missingNative.joinToString { "lib$it.so" }} in ${LinuxEnv.nativeDir}. " +
                "Run server-linux/install.sh to build/link them."
        )
    }
}
