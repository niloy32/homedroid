package android.app

import android.content.Context
import android.content.Intent
import android.os.IBinder

/** Started in-process by [dev.homedroid.linux.ServiceHost]; lifecycle calls run on the main looper. */
abstract class Service : Context() {
    open fun onCreate() {}
    open fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    open fun onDestroy() {}
    open fun onTaskRemoved(rootIntent: Intent?) {}
    abstract fun onBind(intent: Intent?): IBinder?

    fun startForeground(id: Int, n: Notification) { dev.homedroid.linux.Notifications.show(id, n) }
    fun startForeground(id: Int, n: Notification, type: Int) = startForeground(id, n)
    fun stopForeground(flags: Int) {}
    fun stopForeground(remove: Boolean) {}
    fun stopSelf() { dev.homedroid.linux.ServiceHost.stopInstance(this) }
    fun stopSelf(startId: Int) = stopSelf()

    companion object {
        const val START_STICKY = 1
        const val START_NOT_STICKY = 2
        const val STOP_FOREGROUND_REMOVE = 1
        const val STOP_FOREGROUND_DETACH = 2
    }
}

abstract class Activity : Context()

class ActivityManager {
    class MemoryInfo {
        @JvmField var totalMem: Long = 0
        @JvmField var availMem: Long = 0
        @JvmField var threshold: Long = 0
        @JvmField var lowMemory: Boolean = false
    }

    fun getMemoryInfo(out: MemoryInfo) {
        val info = dev.homedroid.linux.LinuxEnv.meminfo()
        out.totalMem = (info["MemTotal"] ?: 0) * 1024
        out.availMem = (info["MemAvailable"] ?: 0) * 1024
        out.threshold = out.totalMem / 20
        out.lowMemory = out.availMem < out.threshold
    }

    val isLowRamDevice: Boolean get() = false
    val memoryClass: Int get() = 512
}

class PendingIntent private constructor() {
    companion object {
        const val FLAG_IMMUTABLE = 0x04000000
        const val FLAG_UPDATE_CURRENT = 0x08000000
        @JvmStatic fun getActivity(ctx: Context, code: Int, intent: Intent, flags: Int) = PendingIntent()
        @JvmStatic fun getService(ctx: Context, code: Int, intent: Intent, flags: Int) = PendingIntent()
        @JvmStatic fun getForegroundService(ctx: Context, code: Int, intent: Intent, flags: Int) = PendingIntent()
        @JvmStatic fun getBroadcast(ctx: Context, code: Int, intent: Intent, flags: Int) = PendingIntent()
    }
}

class NotificationChannel(val id: String, val name: CharSequence, val importance: Int) {
    var description: String? = null
    fun setShowBadge(v: Boolean) {}
    fun setSound(uri: android.net.Uri?, attrs: android.media.AudioAttributes?) {}
    fun enableVibration(v: Boolean) {}
}

/** Notifications become log lines: there is no notification shade on a server. */
class NotificationManager {
    fun createNotificationChannel(c: NotificationChannel) {}
    fun deleteNotificationChannel(id: String) {}
    fun notify(id: Int, n: Notification) = dev.homedroid.linux.Notifications.show(id, n)
    fun notify(tag: String?, id: Int, n: Notification) = notify(id, n)
    fun cancel(id: Int) {}
    fun cancel(tag: String?, id: Int) {}
    fun areNotificationsEnabled() = true

    companion object {
        const val IMPORTANCE_MIN = 1
        const val IMPORTANCE_LOW = 2
        const val IMPORTANCE_DEFAULT = 3
        const val IMPORTANCE_HIGH = 4
    }
}

class Notification internal constructor(val title: CharSequence?, val text: CharSequence?) {
    class Builder(ctx: Context, channel: String) {
        private var title: CharSequence? = null
        private var text: CharSequence? = null
        fun setContentTitle(t: CharSequence?) = apply { title = t }
        fun setContentText(t: CharSequence?) = apply { text = t }
        fun setSmallIcon(id: Int) = this
        fun setOngoing(v: Boolean) = this
        fun setOnlyAlertOnce(v: Boolean) = this
        fun setAutoCancel(v: Boolean) = this
        fun setShowWhen(v: Boolean) = this
        fun setCategory(c: String?) = this
        fun setVisibility(v: Int) = this
        fun setColor(c: Int) = this
        fun setContentIntent(p: PendingIntent?) = this
        fun setDeleteIntent(p: PendingIntent?) = this
        fun setStyle(s: Style?) = apply { if (s is BigTextStyle && s.text != null) text = s.text }
        fun setProgress(max: Int, progress: Int, indeterminate: Boolean) = this
        fun setForegroundServiceBehavior(b: Int) = this
        fun setTimeoutAfter(ms: Long) = this
        fun addAction(a: Action) = this
        fun build() = Notification(title, text)
    }

    open class Style
    class BigTextStyle : Style() {
        var text: CharSequence? = null
        fun bigText(t: CharSequence?) = apply { text = t }
    }

    class Action {
        class Builder(icon: Any?, title: CharSequence?, intent: PendingIntent?) {
            fun build() = Action()
        }
    }

    companion object {
        const val CATEGORY_SERVICE = "service"
        const val CATEGORY_STATUS = "status"
        const val VISIBILITY_PUBLIC = 1
        const val FOREGROUND_SERVICE_IMMEDIATE = 1
    }
}
