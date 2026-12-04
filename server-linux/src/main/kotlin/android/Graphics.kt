@file:Suppress("unused")

package android.graphics

import java.io.File

/** Only used to validate uploaded MacroPads fonts: accept files that look like TTF/OTF/WOFF. */
class Typeface private constructor() {
    companion object {
        @JvmStatic fun createFromFile(f: File): Typeface? {
            val head = f.inputStream().use { it.readNBytes(4) }
            val ok = head.contentEquals(byteArrayOf(0, 1, 0, 0)) || String(head, Charsets.ISO_8859_1) in setOf("OTTO", "true", "wOFF", "wOF2", "ttcf")
            return if (ok) Typeface() else null
        }
        @JvmStatic fun createFromFile(path: String): Typeface? = createFromFile(File(path))
    }
}
