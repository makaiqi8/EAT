package com.mashangkaifan.eat.data.auth

import java.security.KeyStore
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import java.security.KeyStoreSpi
import java.security.cert.Certificate

/** JVM-only provider for exercising production AES/GCM code under Robolectric. */
object FakeAndroidKeyStore {
    private var currentKey: SecretKey? = null

    fun install() {
        if (Security.getProvider("AndroidKeyStore") != null) return
        Security.addProvider(object : Provider("AndroidKeyStore", 1.0, "Robolectric test provider") {
            init {
                put("KeyStore.AndroidKeyStore", FakeKeyStore::class.java.name)
                put("KeyGenerator.AES", FakeAesKeyGenerator::class.java.name)
            }
        })
    }

    class FakeKeyStore : KeyStoreSpi() {
        override fun engineGetKey(alias: String?, password: CharArray?) = currentKey
        override fun engineSetKeyEntry(alias: String?, key: java.security.Key?, password: CharArray?, chain: Array<Certificate>?) {
            currentKey = key as? SecretKey
        }
        override fun engineSetKeyEntry(alias: String?, key: ByteArray?, chain: Array<Certificate>?) = Unit
        override fun engineSetCertificateEntry(alias: String?, cert: Certificate?) = Unit
        override fun engineGetCertificate(alias: String?): Certificate? = null
        override fun engineGetCertificateChain(alias: String?): Array<Certificate>? = null
        override fun engineGetCertificateAlias(cert: Certificate?): String? = null
        override fun engineGetCreationDate(alias: String?): Date? = null
        override fun engineDeleteEntry(alias: String?) { currentKey = null }
        override fun engineAliases(): Enumeration<String> = Collections.enumeration(listOf("fake"))
        override fun engineContainsAlias(alias: String?) = currentKey != null
        override fun engineSize() = if (currentKey == null) 0 else 1
        override fun engineIsKeyEntry(alias: String?) = currentKey != null
        override fun engineIsCertificateEntry(alias: String?) = false
        override fun engineStore(stream: java.io.OutputStream?, password: CharArray?) = Unit
        override fun engineLoad(stream: java.io.InputStream?, password: CharArray?) = Unit
    }

    class FakeAesKeyGenerator : KeyGeneratorSpi() {
        override fun engineInit(random: SecureRandom?) = Unit
        override fun engineInit(keysize: Int, random: SecureRandom?) = Unit
        override fun engineInit(params: AlgorithmParameterSpec?, random: SecureRandom?) = Unit
        override fun engineGenerateKey(): SecretKey {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            return SecretKeySpec(bytes, "AES").also { currentKey = it }
        }
    }
}
