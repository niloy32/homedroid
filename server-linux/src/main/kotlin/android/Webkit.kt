@file:Suppress("unused")

package android.webkit

import java.net.URLConnection

class MimeTypeMap private constructor() {
    fun getMimeTypeFromExtension(ext: String?): String? = when (ext?.lowercase()) {
        null, "" -> null
        "mkv" -> "video/x-matroska"; "webm" -> "video/webm"; "mp4", "m4v" -> "video/mp4"
        "mp3" -> "audio/mpeg"; "flac" -> "audio/flac"; "opus" -> "audio/opus"; "ogg" -> "audio/ogg"; "m4a" -> "audio/mp4"
        "webp" -> "image/webp"; "avif" -> "image/avif"; "heic" -> "image/heic"; "svg" -> "image/svg+xml"
        "json" -> "application/json"; "js", "mjs" -> "text/javascript"; "css" -> "text/css"; "md" -> "text/markdown"
        "wasm" -> "application/wasm"; "apk" -> "application/vnd.android.package-archive"
        else -> URLConnection.guessContentTypeFromName("x.$ext")
    }
    fun getExtensionFromMimeType(mime: String?): String? = null
    fun hasExtension(ext: String?) = getMimeTypeFromExtension(ext) != null

    companion object {
        private val single = MimeTypeMap()
        @JvmStatic fun getSingleton() = single
    }
}
