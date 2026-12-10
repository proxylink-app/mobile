package dev.proxylink.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.security.auth.x500.X500Principal

// the permanent identity of this device for the direct phone link (design: FEATURE_PLAN.md, "přímé spojení telefon-telefon"): one EC P-256 key
// pair in the Android Keystore, made on first use. the private key never leaves the key store. the SHA-256 fingerprint of its certificate is
// what other devices pin, so it is the id of this device for the link. it is not the short lived key of a one-time offer (NfcShare) and it is
// used by the pairing (PhoneLink) and by nothing else yet. if the key is lost (for example the app data is wiped) a new
// one is made and every paired device has to pair again, by design
object PeerIdentity {
    private const val ALIAS = "proxylink-identity"
    private const val VALID_YEARS = 10

    @Synchronized
    fun fingerprint(): ByteArray {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = (ks.getCertificate(ALIAS) as? X509Certificate)
        val cert = existing ?: create(ks)
        return MessageDigest.getInstance("SHA-256").digest(cert.encoded)
    }

    // the key and the certificate of the identity for a TLS connection (the key is made first when it does not exist yet)
    @Synchronized
    fun keyManager(): SingleKeyManager {
        fingerprint()
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val chain = ks.getCertificateChain(ALIAS).map { it as X509Certificate }.toTypedArray()
        return SingleKeyManager(ALIAS, ks.getKey(ALIAS, null) as PrivateKey, chain)
    }

    fun fingerprintHex(): String = fingerprint().joinToString("") { "%02x".format(it) }

    private fun create(ks: KeyStore): X509Certificate {
        val now = System.currentTimeMillis()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
            initialize(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setCertificateSubject(X500Principal("CN=proxylink device"))
                    .setCertificateNotBefore(Date(now - 60_000))
                    .setCertificateNotAfter(Date(now + VALID_YEARS * 365L * 24 * 3600_000L))
                    .build(),
            )
        }.generateKeyPair()
        return ks.getCertificate(ALIAS) as X509Certificate
    }
}
