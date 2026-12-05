package dev.homedroid.linux

import android.security.keystore.KeyGenParameterSpec
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * An "AndroidKeyStore" for Linux: AES keys kept as files in $HOMEDROID_HOME/keystore (0700,
 * keys 0600), outside the preferences they protect. Upstream SecretStore then encrypts secrets
 * (dashboard password, tokens) with AES-GCM exactly as on a phone, instead of storing them as
 * plain text. A phone keeps the key in hardware; here it is only as safe as the data folder.
 */
object KeyFileStore : Provider("AndroidKeyStore", "1.0", "Homedroid for Linux key files") {
    private fun readResolve(): Any = KeyFileStore

    init {
        put("KeyStore.AndroidKeyStore", Spi::class.java.name)
        put("KeyGenerator.AES", Gen::class.java.name)
    }

    fun install() { if (Security.getProvider(name) == null) Security.addProvider(this) }

    private val dir get() = File(LinuxEnv.home, "keystore").also { if (it.mkdirs()) LinuxEnv.private0700(it) }
    private fun file(alias: String) = File(dir, alias.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".key")

    internal fun load(alias: String): SecretKey? = file(alias).takeIf { it.isFile }?.readBytes()?.let { SecretKeySpec(it, "AES") }

    internal fun save(alias: String, key: SecretKey) {
        val f = file(alias)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(byteArrayOf())
        LinuxEnv.private0600(tmp)
        tmp.writeBytes(key.encoded)
        check(tmp.renameTo(f)) { "couldn't save key $alias" }
    }

    class Spi : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?): Key? = load(alias)
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineGetCreationDate(alias: String): Date? = file(alias).takeIf { it.exists() }?.let { Date(it.lastModified()) }
        override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<out Certificate>?) {
            save(alias, key as? SecretKey ?: throw java.security.KeyStoreException("only secret keys"))
        }
        override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) = save(alias, SecretKeySpec(key, "AES"))
        override fun engineSetCertificateEntry(alias: String, cert: Certificate) = throw java.security.KeyStoreException("no certificates")
        override fun engineDeleteEntry(alias: String) { file(alias).delete() }
        override fun engineAliases(): Enumeration<String> =
            Collections.enumeration(dir.listFiles().orEmpty().filter { it.name.endsWith(".key") }.map { it.name.removeSuffix(".key") })
        override fun engineContainsAlias(alias: String) = file(alias).isFile
        override fun engineSize() = dir.listFiles().orEmpty().count { it.name.endsWith(".key") }
        override fun engineIsKeyEntry(alias: String) = engineContainsAlias(alias)
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCertificateAlias(cert: Certificate): String? = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) {}
        override fun engineLoad(stream: InputStream?, password: CharArray?) {}
    }

    /** Generates the key and saves it under the spec's alias, like Android's keystore does. */
    class Gen : KeyGeneratorSpi() {
        private var alias: String? = null
        private var bits = 256
        private var random: SecureRandom = SecureRandom()
        override fun engineInit(random: SecureRandom?) { random?.let { this.random = it } }
        override fun engineInit(params: AlgorithmParameterSpec?, random: SecureRandom?) {
            val spec = params as? KeyGenParameterSpec ?: throw java.security.InvalidAlgorithmParameterException("KeyGenParameterSpec needed")
            alias = spec.keystoreAlias; bits = spec.keySize; random?.let { this.random = it }
        }
        override fun engineInit(keysize: Int, random: SecureRandom?) { bits = keysize; random?.let { this.random = it } }
        override fun engineGenerateKey(): SecretKey {
            val key = SecretKeySpec(ByteArray(bits / 8).also(random::nextBytes), "AES")
            alias?.let { save(it, key) }
            return key
        }
    }
}
