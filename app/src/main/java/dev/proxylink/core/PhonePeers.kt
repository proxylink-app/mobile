package dev.proxylink.core

import java.security.MessageDigest

// a phone or tablet this device is paired with for the direct link (design: FEATURE_PLAN.md). [id] is the SHA-256 fingerprint (64 lower case hex
// characters) of the identity certificate of that device: what is pinned, and nothing else is trusted. [kind] is "phone" or "tablet"
data class PhonePeer(val id: String, val name: String, val kind: String, val pairedAt: Long)

// the list of paired phones as one text (one line per device: id, kind, time, name, separated by tabs), kept in Prefs.phonePeers. these
// functions only parse, check and change that text; they do not touch the network, the key store or the disk. a damaged line is skipped, never trusted
object PhonePeers {
    const val MAX = 32
    private const val NAME_MAX = 40
    private val ID = Regex("[0-9a-f]{64}")
    private val KINDS = setOf("phone", "tablet")

    fun isId(s: String) = ID.matches(s)

    // a name from the other device is shown to the user, so it is cut and stripped of control characters (tabs and line breaks included)
    fun cleanName(raw: String): String = raw.filter { !it.isISOControl() }.trim().take(NAME_MAX).ifBlank { "?" }

    fun parse(text: String): List<PhonePeer> {
        val seen = HashSet<String>()
        val out = ArrayList<PhonePeer>()
        for (line in text.split('\n')) {
            val f = line.split('\t', limit = 4)
            if (f.size != 4) continue
            val time = f[2].toLongOrNull() ?: continue
            if (!isId(f[0]) || f[1] !in KINDS || time < 0 || !seen.add(f[0])) continue
            out.add(PhonePeer(f[0], cleanName(f[3]), f[1], time))
            if (out.size >= MAX) break
        }
        return out
    }

    fun format(list: List<PhonePeer>): String = list.joinToString("\n") { "${it.id}\t${it.kind}\t${it.pairedAt}\t${cleanName(it.name)}" }

    // adds a device, or renews one with the same id (a new name or time). null when the list is full or the device is not valid: nothing is
    // dropped to make room, because a pinned device the user trusted must not disappear by itself
    fun add(list: List<PhonePeer>, p: PhonePeer): List<PhonePeer>? {
        if (!isId(p.id) || p.kind !in KINDS || p.pairedAt < 0) return null
        val clean = p.copy(name = cleanName(p.name))
        val i = list.indexOfFirst { it.id == p.id }
        if (i >= 0) return list.toMutableList().also { it[i] = clean }
        return if (list.size >= MAX) null else list + clean
    }

    fun remove(list: List<PhonePeer>, id: String): List<PhonePeer> = list.filter { it.id != id }

    // the paired device whose identity fingerprint is exactly [fingerprint] (the raw 32 bytes of the SHA-256), compared in constant time
    fun find(list: List<PhonePeer>, fingerprint: ByteArray): PhonePeer? {
        val given = fingerprint.joinToString("") { "%02x".format(it) }.toByteArray()
        var hit: PhonePeer? = null
        for (p in list) if (MessageDigest.isEqual(p.id.toByteArray(), given)) hit = p
        return hit
    }
}
