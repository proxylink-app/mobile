package dev.proxylink.core

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// the key agreement of sending to a device nearby (docs/nearby.md, point 6). no network and no android classes, only the JDK, so it can be tested on
// a computer. both phones make a temporary P-256 key, swap the public halves and a nonce over bluetooth, and get the same session key (ECDH, then
// HKDF-SHA256). the 6 digits the two people compare come from both public keys and both nonces. what must stay secret later (the name and password
// of the hotspot, the ticket) is sealed with the session key (AES-256-GCM). the code only shows that both people see the same exchange
object NearbyCrypto {
    const val CODE_DIGITS = 6
    const val NONCE_BYTES = 16
    private const val GCM_NONCE_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private val random = SecureRandom()

    private val curve: ECParameterSpec by lazy {
        val p = AlgorithmParameters.getInstance("EC")
        p.init(ECGenParameterSpec("secp256r1"))
        p.getParameterSpec(ECParameterSpec::class.java)
    }

    fun newKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").also { it.initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()

    fun newNonce(): ByteArray = ByteArray(NONCE_BYTES).also { random.nextBytes(it) }

    // the public key as it goes over the air: 65 bytes, 0x04 and the two 32 byte coordinates
    fun publicBytes(pub: PublicKey): ByteArray {
        val w = (pub as java.security.interfaces.ECPublicKey).w
        return byteArrayOf(0x04) + fixed(w.affineX) + fixed(w.affineY)
    }

    // null when the bytes are not a point of the curve (a wrong length, a wrong marker, a point off the curve)
    fun publicFromBytes(b: ByteArray): PublicKey? {
    return try {
        if (b.size != 65 || b[0] != 0x04.toByte()) {
            null
        } else {
            val x = BigInteger(1, b.copyOfRange(1, 33))
            val y = BigInteger(1, b.copyOfRange(33, 65))
            // checked here and not left to the provider: y^2 = x^3 + ax + b (mod p), and both coordinates below p
            val p = (curve.curve.field as java.security.spec.ECFieldFp).p
            if (x >= p || y >= p || y.multiply(y).mod(p) != x.pow(3).add(curve.curve.a.multiply(x)).add(curve.curve.b).mod(p)) {
                null
            } else {
                KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), curve))
            }
        }
    } catch (e: Exception) {
        null
    }
}

    fun sharedSecret(own: PrivateKey, peer: PublicKey): ByteArray =
        KeyAgreement.getInstance("ECDH").also { it.init(own); it.doPhase(peer, true) }.generateSecret()

    // HKDF-SHA256 (RFC 5869): the salt is the two nonces, the info names the use and holds both public keys, so a key made for another pair or another
    // purpose is different. the sender is always first, so both sides get the same key
    fun sessionKey(secret: ByteArray, senderPub: ByteArray, receiverPub: ByteArray, senderNonce: ByteArray, receiverNonce: ByteArray): ByteArray {
        val prk = hmac(senderNonce + receiverNonce, secret)
        val info = "proxylink-nearby-v1".toByteArray() + lp(senderPub) + lp(receiverPub)
        return hmac(prk, info + byteArrayOf(1))
    }

    // the 6 digits both people compare. every part has a 2 byte length in front, the sender is first (same idea as PairCode)
    fun code(senderPub: ByteArray, receiverPub: ByteArray, senderNonce: ByteArray, receiverNonce: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update("proxylink-nearby-code-v1".toByteArray())
        for (part in listOf(senderPub, receiverPub, senderNonce, receiverNonce)) md.update(lp(part))
        val h = md.digest()
        val n = ((h[0].toLong() and 0xFF) shl 24) or ((h[1].toLong() and 0xFF) shl 16) or ((h[2].toLong() and 0xFF) shl 8) or (h[3].toLong() and 0xFF)
        return (n % 1_000_000L).toString().padStart(CODE_DIGITS, '0')
    }

    // AES-256-GCM: a fresh 12 byte nonce in front of the cipher text, the aad (which transfer and which direction) is authenticated and not sent
    fun seal(key: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        require(key.size == 32) { "key must be 32 bytes" }
        val nonce = ByteArray(GCM_NONCE_BYTES).also { random.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        c.updateAAD(aad)
        return nonce + c.doFinal(plain)
    }

    // null when anything is wrong (a changed byte, another key, another aad, too short)
    fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray? = try {
        if (key.size != 32 || sealed.size < GCM_NONCE_BYTES + GCM_TAG_BITS / 8) null
        else {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, sealed.copyOfRange(0, GCM_NONCE_BYTES)))
            c.updateAAD(aad)
            c.doFinal(sealed, GCM_NONCE_BYTES, sealed.size - GCM_NONCE_BYTES)
        }
    } catch (e: Exception) { null }

    fun same(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").also { it.init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

    private fun lp(part: ByteArray): ByteArray {
        require(part.size <= 0xFFFF) { "part too long" }
        return byteArrayOf(((part.size shr 8) and 0xFF).toByte(), (part.size and 0xFF).toByte()) + part
    }

    // a coordinate as exactly 32 bytes (BigInteger drops leading zeros and may add a sign byte)
    private fun fixed(v: BigInteger): ByteArray {
        val raw = v.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }
}
