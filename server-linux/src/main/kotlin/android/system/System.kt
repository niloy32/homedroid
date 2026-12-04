package android.system

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermission

class ErrnoException(val functionName: String, val errno: Int, cause: Throwable? = null) :
    Exception("$functionName failed: errno $errno", cause)

class StructStat(@JvmField val st_mode: Int, @JvmField val st_size: Long, @JvmField val st_mtime: Long, @JvmField val st_uid: Int)

object OsConstants {
    const val SIGKILL = 9
    const val SIGTERM = 15
    const val SIGINT = 2
    const val _SC_CLK_TCK = 2
    const val ENOENT = 2
    const val EEXIST = 17
    const val EACCES = 13
    const val S_IFMT = 0xF000
    const val S_IFDIR = 0x4000
    const val S_IFLNK = 0xA000
    const val S_IFREG = 0x8000
    @JvmStatic fun S_ISDIR(mode: Int) = mode and S_IFMT == S_IFDIR
    @JvmStatic fun S_ISLNK(mode: Int) = mode and S_IFMT == S_IFLNK
    @JvmStatic fun S_ISREG(mode: Int) = mode and S_IFMT == S_IFREG
}

/** The few libc calls upstream uses, through java.nio and ProcessHandle instead of JNI. */
object Os {
    private fun p(path: String): Path = Paths.get(path)

    @JvmStatic fun symlink(target: String, link: String) {
        try { Files.createSymbolicLink(p(link), p(target)) }
        catch (e: java.nio.file.FileAlreadyExistsException) { throw ErrnoException("symlink", OsConstants.EEXIST, e) }
        catch (e: IOException) { throw ErrnoException("symlink", OsConstants.EACCES, e) }
    }

    @JvmStatic fun readlink(path: String): String =
        try { Files.readSymbolicLink(p(path)).toString() } catch (e: IOException) { throw ErrnoException("readlink", OsConstants.ENOENT, e) }

    @JvmStatic fun lstat(path: String): StructStat {
        val f = p(path)
        if (!Files.exists(f, LinkOption.NOFOLLOW_LINKS)) throw ErrnoException("lstat", OsConstants.ENOENT)
        return try {
            val mode = Files.getAttribute(f, "unix:mode", LinkOption.NOFOLLOW_LINKS) as Int
            val size = Files.getAttribute(f, "unix:size", LinkOption.NOFOLLOW_LINKS) as Long
            val uid = Files.getAttribute(f, "unix:uid", LinkOption.NOFOLLOW_LINKS) as Int
            val mtime = Files.getLastModifiedTime(f, LinkOption.NOFOLLOW_LINKS).toMillis() / 1000
            StructStat(mode, size, mtime, uid)
        } catch (e: IOException) { throw ErrnoException("lstat", OsConstants.EACCES, e) }
    }

    @JvmStatic fun stat(path: String): StructStat = lstat(File(path).canonicalPath)

    @JvmStatic fun chmod(path: String, mode: Int) {
        val perms = mutableSetOf<PosixFilePermission>()
        val all = PosixFilePermission.entries // OWNER_READ .. OTHERS_EXECUTE, high bit first
        for ((i, perm) in all.withIndex()) if (mode and (1 shl (8 - i)) != 0) perms.add(perm)
        try { Files.setPosixFilePermissions(p(path), perms) } catch (e: IOException) { throw ErrnoException("chmod", OsConstants.EACCES, e) }
    }

    @JvmStatic fun kill(pid: Int, signal: Int) {
        // Process groups too (negative pid), as the supervisor uses them.
        val rc = ProcessBuilder("kill", "-$signal", "--", pid.toString()).redirectErrorStream(true)
            .start().also { it.inputStream.readBytes() }.waitFor()
        if (rc != 0) throw ErrnoException("kill", 3)
    }

    @JvmStatic fun sysconf(name: Int): Long = when (name) {
        OsConstants._SC_CLK_TCK -> 100L
        else -> -1L
    }

    @JvmStatic fun getpid(): Int = ProcessHandle.current().pid().toInt()
    @JvmStatic fun getuid(): Int = (Files.getAttribute(p("/proc/self"), "unix:uid") as Int)
    @JvmStatic fun getenv(name: String): String? = System.getenv(name)
}
