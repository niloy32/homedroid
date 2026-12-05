@file:Suppress("unused", "UNUSED_PARAMETER")

package android.security.keystore

import java.security.spec.AlgorithmParameterSpec

/** Key parameters, as upstream SecretStore builds them for its AES-GCM key. */
object KeyProperties {
    const val KEY_ALGORITHM_AES = "AES"
    const val BLOCK_MODE_GCM = "GCM"
    const val ENCRYPTION_PADDING_NONE = "NoPadding"
    const val PURPOSE_ENCRYPT = 1
    const val PURPOSE_DECRYPT = 2
}

class KeyGenParameterSpec private constructor(val keystoreAlias: String, val keySize: Int) : AlgorithmParameterSpec {
    class Builder(private val alias: String, purposes: Int) {
        private var size = 256
        fun setBlockModes(vararg m: String) = this
        fun setEncryptionPaddings(vararg p: String) = this
        fun setKeySize(bits: Int) = apply { size = bits }
        fun setUserAuthenticationRequired(v: Boolean) = this
        fun setRandomizedEncryptionRequired(v: Boolean) = this
        fun build() = KeyGenParameterSpec(alias, size)
    }
}
