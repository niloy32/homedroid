package android.content.pm

import dev.homedroid.linux.LinuxEnv

object PackageManager {
    const val PERMISSION_GRANTED = 0
    const val PERMISSION_DENIED = -1
    const val GET_META_DATA = 0x80

    fun getPackageInfo(name: String, flags: Int): PackageInfo = PackageInfo
}

object PackageInfo {
    val versionName: String? get() = LinuxEnv.versionName
    val longVersionCode: Long get() = LinuxEnv.versionCode
    @Suppress("DEPRECATION") val versionCode: Int get() = LinuxEnv.versionCode.toInt()
    /** Start of this server process: changes on every upgrade/restart, like an APK update. */
    val lastUpdateTime: Long get() = LinuxEnv.startedAt
    val firstInstallTime: Long get() = LinuxEnv.startedAt
}

object ApplicationInfo {
    /** Folder of bundled binaries, named after the Android ABI folder (arm64, x86_64). */
    val nativeLibraryDir: String get() = LinuxEnv.nativeDir.path
    val dataDir: String get() = LinuxEnv.home.path
}

object ServiceInfo {
    const val FOREGROUND_SERVICE_TYPE_SPECIAL_USE = 0x40000000
    const val FOREGROUND_SERVICE_TYPE_CAMERA = 0x40
    const val FOREGROUND_SERVICE_TYPE_MICROPHONE = 0x80
}
