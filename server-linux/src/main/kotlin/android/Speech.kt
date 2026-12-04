@file:Suppress("unused", "UNUSED_PARAMETER")

package android.speech.tts

import android.content.Context

/** No text-to-speech engine on Linux yet: it reports failure, and routines say so. */
class TextToSpeech(ctx: Context, listener: OnInitListener) {
    fun interface OnInitListener { fun onInit(status: Int) }

    init { listener.onInit(ERROR) }

    fun speak(text: CharSequence, queueMode: Int, params: android.os.Bundle?, utteranceId: String?): Int = ERROR
    fun setAudioAttributes(a: android.media.AudioAttributes?): Int = ERROR
    fun setOnUtteranceProgressListener(l: Any?): Int = ERROR
    fun stop(): Int = SUCCESS
    fun shutdown() {}

    companion object {
        const val SUCCESS = 0
        const val ERROR = -1
        const val QUEUE_FLUSH = 0
        const val QUEUE_ADD = 1
        @JvmStatic fun getMaxSpeechInputLength() = 4000
    }
}
