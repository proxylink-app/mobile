package dev.proxylink.core

import java.net.Socket
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

// the TLS side of the direct phone link (design: FEATURE_PLAN.md, "přímé spojení telefon-telefon"). there is no certificate authority: both
// sides present a self-signed certificate and what counts is its SHA-256 fingerprint. the client pins the fingerprint of the server it was told
// about (the ticket); the server accepts a client only when [allow] knows its fingerprint (a new device while pairing, a paired one later).
// plain java: nothing here needs android, so the same code runs in a normal jvm test
object PhoneLinkTls {
    fun fingerprint(cert: Certificate): ByteArray = MessageDigest.getInstance("SHA-256").digest(cert.encoded)

    // TLS 1.3 only: no older protocol to be pushed down to
    fun harden(s: SSLSocket) { s.enabledProtocols = arrayOf("TLSv1.3") }

    // the server wants a client certificate and lets only [allow]ed fingerprints through; the handshake fails for anyone else
    fun serverContext(keys: Array<KeyManager>, allow: (ByteArray) -> Boolean): SSLContext {
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("no certificate")
                if (!allow(fingerprint(leaf))) throw CertificateException("unknown device")
            }
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = throw CertificateException("server side only")
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        return SSLContext.getInstance("TLS").apply { init(keys, arrayOf<TrustManager>(tm), SecureRandom()) }
    }

    // the client accepts exactly one server certificate: the one with the fingerprint it was given (constant time compare)
    fun clientContext(keys: Array<KeyManager>, serverFp: ByteArray): SSLContext {
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = throw CertificateException("client side only")
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("no certificate")
                if (!MessageDigest.isEqual(fingerprint(leaf), serverFp)) throw CertificateException("not the expected device")
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        return SSLContext.getInstance("TLS").apply { init(keys, arrayOf<TrustManager>(tm), SecureRandom()) }
    }

    // the fingerprint of the certificate the other side showed in a finished handshake
    fun peerFingerprint(s: SSLSocket): ByteArray = fingerprint(s.session.peerCertificates.first())
}

// a key manager that always answers with one key: the identity of this device. the default one would pick any matching key in the key store,
// and the key store also holds the short lived keys of one-time offers
class SingleKeyManager(private val alias: String, private val key: PrivateKey, private val chain: Array<X509Certificate>) : X509ExtendedKeyManager() {
    override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> = arrayOf(alias)
    override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String = alias
    override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> = arrayOf(alias)
    override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String = alias
    override fun getCertificateChain(alias: String?): Array<X509Certificate>? = if (alias == this.alias) chain else null
    override fun getPrivateKey(alias: String?): PrivateKey? = if (alias == this.alias) key else null
}
