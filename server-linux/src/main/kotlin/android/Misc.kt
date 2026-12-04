// Small Android types upstream server code touches, grouped in one file.
@file:Suppress("unused", "UNUSED_PARAMETER")

package android.util

import java.io.File
import java.io.FileOutputStream

object Log {
    @JvmStatic fun w(tag: String, msg: String): Int { System.err.println("W/$tag: $msg"); return 0 }
    @JvmStatic fun w(tag: String, msg: String, t: Throwable?): Int { System.err.println("W/$tag: $msg ${t ?: ""}"); return 0 }
    @JvmStatic fun e(tag: String, msg: String): Int { System.err.println("E/$tag: $msg"); return 0 }
    @JvmStatic fun e(tag: String, msg: String, t: Throwable?): Int { System.err.println("E/$tag: $msg ${t ?: ""}"); return 0 }
    @JvmStatic fun i(tag: String, msg: String): Int { println("I/$tag: $msg"); return 0 }
    @JvmStatic fun d(tag: String, msg: String): Int = 0
}

/** Same contract as Android's: write to "<name>.new", then rename over the original. */
class AtomicFile(val baseFile: File) {
    private val newFile = File(baseFile.path + ".new")
    fun startWrite(): FileOutputStream { baseFile.parentFile?.mkdirs(); return FileOutputStream(newFile) }
    fun finishWrite(out: FileOutputStream) {
        out.fd.sync(); out.close()
        if (!newFile.renameTo(baseFile)) throw java.io.IOException("rename failed: $baseFile")
    }
    fun failWrite(out: FileOutputStream) { runCatching { out.close() }; newFile.delete() }
    fun openRead(): java.io.FileInputStream = java.io.FileInputStream(baseFile)
    fun readFully(): ByteArray = baseFile.readBytes()
    fun exists() = baseFile.exists()
    fun delete() { baseFile.delete(); newFile.delete() }
}

class Size(val width: Int, val height: Int)
class Range<T : Comparable<T>>(val lower: T, val upper: T)
