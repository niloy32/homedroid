package android.content.res

/** No Android resources on Linux; [dev.homedroid.R] ids map to fixed English strings here. */
object Resources {
    fun getString(id: Int): String = dev.homedroid.R.strings[id] ?: "#$id"
    fun getString(id: Int, vararg args: Any?): String = String.format(getString(id), *args)
}
