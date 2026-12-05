package dev.homedroid.linux

import dev.homedroid.Config
import dev.homedroid.ServerService
import java.util.concurrent.CountDownLatch

/**
 * Homedroid for Linux: starts the same ServerService the phone app starts, in-process.
 * The dashboard then listens on :8800 as on a phone.
 *
 *   homedroid-server                    run the server
 *   homedroid-server --show-password    print the dashboard password
 *   homedroid-server --set-password     read a new dashboard password from stdin
 *   homedroid-server --version
 */
fun main(args: Array<String>) {
    KeyFileStore.install()
    when (args.firstOrNull()) {
        "--version" -> { println("Homedroid ${LinuxEnv.versionName}"); return }
        "--show-password" -> {
            // Reading the password creates one when none exists; leave that to the server, or
            // a run racing its first start would save a password the server then replaces.
            if (!hasPassword()) { System.err.println("No password yet: start the server once first."); kotlin.system.exitProcess(1) }
            println(Config(LinuxEnv.app).dashboardPassword); return
        }
        "--set-password" -> {
            val pw = readlnOrNull()?.trim().orEmpty()
            require(pw.length >= 8) { "Use at least 8 characters" }
            Config(LinuxEnv.app).dashboardPassword = pw
            println("Dashboard password changed; restart the server to sign out existing sessions.")
            return
        }
        null -> {}
        else -> { System.err.println("Unknown option ${args[0]}; see --version, --show-password, --set-password"); return }
    }

    println("Homedroid ${LinuxEnv.versionName} (${LinuxEnv.abi}) — data in ${LinuxEnv.home}")
    Preflight.check()
    // The phone shows the password in its app; here the first start prints it once.
    val firstRun = !hasPassword()
    val password = Config(LinuxEnv.app).dashboardPassword
    if (firstRun) println("Dashboard password: $password   (show it again with: homedroid-server --show-password)")

    val stopped = CountDownLatch(1)
    Runtime.getRuntime().addShutdownHook(Thread {
        println("Stopping Homedroid…")
        runCatching { ServiceHost.stopAll() }
        stopped.countDown()
    })
    ServerService.start(LinuxEnv.app)
    stopped.await()
}

private fun hasPassword() = LinuxEnv.app.getSharedPreferences("config", 0).let {
    it.contains("dashboard_password") || it.contains("dashboard_password.enc")
}
