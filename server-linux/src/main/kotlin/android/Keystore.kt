@file:Suppress("unused", "UNUSED_PARAMETER")

package android.security.keystore

import java.security.spec.AlgorithmParameterSpec

/**
 * Types only. There is no "AndroidKeyStore" provider on Linux, so KeyStore.getInstance fails
 * and upstream SecretStore keeps secrets in its preferences file, which LinuxEnv creates 0600.
 */
object KeyProperties {
    const val KEY_ALGORITHM_AES = "AES"
    const val BLOCK_MODE_GCM = "GCM"
    const val ENCRYPTION_PADDING_NONE = "NoPadding"
    const val PURPOSE_ENCRYPT = 1
    const val PURPOSE_DECRYPT = 2
}

class KeyGenParameterSpec private constructor() : AlgorithmParameterSpec {
    class Builder(alias: String, purposes: Int) {
        fun setBlockModes(vararg m: String) = this
        fun setEncryptionPaddings(vararg p: String) = this
        fun setKeySize(bits: Int) = this
        fun setUserAuthenticationRequired(v: Boolean) = this
        fun build() = KeyGenParameterSpec()
    }
}
