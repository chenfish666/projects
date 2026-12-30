package io.github.chenfish666.podspanel.core

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * The two keys that belong to one pair of AirPods and never change. The AirPods hand them to a
 * device they are paired with over the direct connection; a phone that cannot open that
 * connection can be given them from a computer instead (see the README).
 *
 * @param identity recognises the pair behind its ever-changing Bluetooth address
 * @param encryption reads the encrypted part of the broadcast, which has levels in 1% steps
 */
class PairKeys(private val identity: ByteArray, private val encryption: ByteArray?) {

    val hasEncryption: Boolean get() = encryption != null

    /**
     * Whether [address] was made with the identity key. As the Bluetooth specification defines
     * for resolvable private addresses, the lower three bytes are a hash of the upper three.
     * Some phones report addresses back to front, so both directions are tried.
     */
    fun matches(address: String?): Boolean {
        val octets = address?.split(':')?.map { it.toIntOrNull(16) ?: return false } ?: return false
        if (octets.size != 6 || octets.any { it !in 0..255 }) return false
        val bytes = ByteArray(6) { octets[it].toByte() }
        // The AirPods and a Mac give the key back to front, Windows gives it the way the
        // specification writes it. Trying both saves the user from having to know.
        return listOf(identity.reversedArray(), identity).any { key ->
            resolves(bytes, key) || resolves(bytes.reversedArray(), key)
        }
    }

    private fun resolves(address: ByteArray, key: ByteArray): Boolean {
        if (address[0].toInt() and 0xC0 != 0x40) return false
        val block = ByteArray(16)
        address.copyInto(block, destinationOffset = 13, startIndex = 0, endIndex = 3)
        val hash = aes(Cipher.ENCRYPT_MODE, key, block) ?: return false
        return (0 until 3).all { hash[13 + it] == address[3 + it] }
    }

    /**
     * Replaces the levels of [status], which come in steps of 10%, by the exact ones from the
     * encrypted end of the [record] it was read from. Returns it unchanged when the key does
     * not fit, which shows in levels that contradict the readable ones.
     */
    fun refine(status: PodsStatus, record: ByteArray): PodsStatus {
        val key = encryption ?: return status
        if (record.size < 25 || !status.model.dual) return status
        val plain = aes(Cipher.DECRYPT_MODE, key, record.copyOfRange(record.size - 16, record.size)) ?: return status

        // As in the readable part, the primary earbud comes first; bit 5 says whether it is the left.
        val leftFirst = (record[3].toInt() shr 5) and 1 == 1
        val left = plain[if (leftFirst) 1 else 2].toInt() and 0xFF
        val right = plain[if (leftFirst) 2 else 1].toInt() and 0xFF
        val case = plain[3].toInt() and 0xFF

        fun fits(raw: Int, tenths: Int?) = tenths == null || abs((raw and 0x7F) - tenths) <= 10
        if (!fits(left, status.left) || !fits(right, status.right) || !fits(case, status.case)) return status
        return status.copy(
            left = status.left?.let { left and 0x7F },
            right = status.right?.let { right and 0x7F },
            case = status.case?.let { case and 0x7F },
        )
    }

    private fun aes(mode: Int, key: ByteArray, block: ByteArray): ByteArray? = try {
        Cipher.getInstance("AES/ECB/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"))
            doFinal(block)
        }
    } catch (e: GeneralSecurityException) {
        null
    }

    /** For storage. */
    fun encode(): String = "IRK " + hex(identity) + (encryption?.let { " ENC " + hex(it) } ?: "")

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02X".format(it) }

    companion object {
        private const val KEY_BYTES = 16
        private val HEX_RUN = Regex("(?<![0-9A-Za-z])[0-9A-Fa-f]{2}(?:[ :-]?[0-9A-Fa-f]{2})*(?![0-9A-Za-z])")

        /**
         * Finds the keys in pasted text. A key is 16 bytes in hex, with or without separators.
         * A label containing "ENC" in front marks the encryption key; without labels, the
         * identity key comes first. Null when there is no identity key.
         */
        fun parse(text: String?): PairKeys? {
            var identity: ByteArray? = null
            var encryption: ByteArray? = null
            var end = 0
            for (match in HEX_RUN.findAll(text ?: return null)) {
                val digits = match.value.filter { it.isLetterOrDigit() }
                val bytes = ByteArray(digits.length / 2) { digits.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
                // One key, or both in a row. Any other length is a slip in copying: better no key
                // than a wrong one, with which the own pair would count as a stranger's.
                if (bytes.size != KEY_BYTES && bytes.size != 2 * KEY_BYTES) continue
                val label = text.substring(end, match.range.first)
                end = match.range.last + 1
                for (key in bytes.toList().chunked(KEY_BYTES).map { it.toByteArray() }) {
                    if (label.contains("enc", ignoreCase = true) || identity != null) {
                        if (encryption == null) encryption = key
                    } else {
                        identity = key
                    }
                }
            }
            return identity?.let { PairKeys(it, encryption) }
        }
    }
}
