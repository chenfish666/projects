package io.github.chenfish666.podspanel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class PairKeysTest {

    // Key and address that belong together, as published in the CAPod project's test suite.
    private val irk = "79-04-65-1E-E2-CC-D9-26-F2-6E-20-EE-3E-CC-DE-79"
    private val enc = "3A9C8157E6447FF2FB8E07636C99E129"

    @Test
    fun `an address made with the key is recognised, in either direction`() {
        val keys = PairKeys.parse(irk)!!
        assertTrue(keys.matches("5A:16:2B:91:D1:CD"))
        assertTrue(keys.matches("CD:D1:91:2B:16:5A"))
    }

    @Test
    fun `other addresses and other keys do not match`() {
        val keys = PairKeys.parse(irk)!!
        assertFalse(keys.matches("5A:16:2B:91:D1:CE"))
        assertFalse(PairKeys.parse(irk.dropLast(2) + "AA")!!.matches("5A:16:2B:91:D1:CD"))
        for (bad in listOf(null, "", "5A:16:2B", "5A:16:2B:91:D1:XX", "5A:16:2B:91:D1:1CD")) assertFalse(keys.matches(bad))
    }

    @Test
    fun `specification example of the address hash`() {
        // Bluetooth Core Specification, sample data for the random address hash function ah.
        val keys = PairKeys.parse("ec0234a357c8ad05341010a60a397d9b")!!
        assertTrue(keys.matches("70:81:94:0D:FB:AA"))
    }

    @Test
    fun `keys are found in what the tools print`() {
        val both = PairKeys.parse("IRK: 79 04 65 1E E2 CC D9 26 F2 6E 20 EE 3E CC DE 79\nENC: $enc")!!
        assertTrue(both.matches("5A:16:2B:91:D1:CD"))
        assertTrue(both.hasEncryption)
        // The Mac keychain lists the encryption key first.
        val mac = PairKeys.parse("<key>MagicAccEncKey</key><string>$enc</string><key>MagicAccIRK</key><string>$irk</string>")!!
        assertTrue(mac.matches("5A:16:2B:91:D1:CD"))
        assertTrue(mac.hasEncryption)
        assertTrue(PairKeys.parse(both.encode())!!.matches("5A:16:2B:91:D1:CD"))
        assertFalse(PairKeys.parse(irk)!!.hasEncryption)
    }

    @Test
    fun `text without an identity key gives nothing`() {
        for (bad in listOf(null, "", "hello", "79 04 65", "ENC: $enc", irk + "FF")) assertNull(PairKeys.parse(bad))
    }

    /** A status record whose encrypted end holds the given bytes, encrypted with [enc]. */
    private fun record(status: Int, pods: Int, flagsAndCase: Int, vararg plain: Int): ByteArray {
        val key = ByteArray(16) { enc.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val end = Cipher.getInstance("AES/ECB/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
            doFinal(ByteArray(16) { (plain.getOrNull(it) ?: 0).toByte() })
        }
        val head = intArrayOf(0x01, 0x30, 0x20, status, pods, flagsAndCase, 0x31, 0x00, 0x04)
        return ByteArray(9) { head[it].toByte() } + end
    }

    private fun read(record: ByteArray): PodsStatus = ProximityParser.parse(byteArrayOf(0x07, 0x19) + record)!!

    @Test
    fun `exact levels replace the tenths on the right side`() {
        val keys = PairKeys.parse("$irk $enc")!!
        // Left earbud primary, left 87% and right 93%, case 61%: the low nibble is the left one's.
        val left = record(0x20, 0x98, 0x06, 0, 87, 93, 61)
        keys.refine(read(left), left).let { assertEquals(listOf(87, 93, 61), listOf(it.left, it.right, it.case)) }
        // Right earbud primary: the same levels, sent the other way round.
        val right = record(0x00, 0x89, 0x06, 0, 93, 87, 61)
        keys.refine(read(right), right).let { assertEquals(listOf(87, 93, 61), listOf(it.left, it.right, it.case)) }
    }

    @Test
    fun `charging bit is not part of the level, and unknown levels stay unknown`() {
        val keys = PairKeys.parse("$irk $enc")!!
        val r = record(0x20, 0x98, 0x0F, 0, 0x80 or 87, 93, 0xFF)
        keys.refine(read(r), r).let { assertEquals(listOf(87, 93, null), listOf(it.left, it.right, it.case)) }
    }

    @Test
    fun `levels that contradict the readable ones are not used`() {
        val keys = PairKeys.parse("$irk $enc")!!
        val r = record(0x20, 0x98, 0x06, 0, 12, 93, 61)
        assertEquals(80, keys.refine(read(r), r).left)
    }
}
