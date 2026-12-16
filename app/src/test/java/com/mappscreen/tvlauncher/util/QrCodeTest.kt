package com.mappscreen.tvlauncher.util

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.decoder.Mode
import com.google.zxing.qrcode.decoder.Version
import com.google.zxing.qrcode.encoder.Encoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Verifies [QrCode] against ZXing, used here only as an independent decoder and reference encoder. */
class QrCodeTest {
    private val pairingUrl = "http://192.168.1.50:8642/#pair=ABCD2345"

    private val samples = listOf(
        "",
        "a",
        "7",
        pairingUrl,
        "Contraseña del salón: ñandú, pingüino, café, Ærøskøbing, 你好 🎬📺 👨‍👩‍👧",
        "é",
        // ~300 bytes: needs a much higher version than the URL at every ECC level.
        """{"device":"Salon TV","apps":[""" +
            (1..12).joinToString(",") { "\"com.example.app$it\"" } + """],"schedule":"mon-fri 17:00-20:00"}""",
        randomText(700, Random(1)),
        randomText(1200, Random(2)),
        "€".repeat(400), // 1200 UTF-8 bytes of multi-byte characters
    )

    @Test
    fun sampleSizes() {
        assertTrue(samples[6].toByteArray().size in 280..320)
        // The long samples must need version >= 7 (size >= 45) at every level so version info is exercised.
        for (text in samples.drop(6)) for (ecc in QrCode.Ecc.values()) {
            assertTrue("${text.length} chars at $ecc", QrCode.encode(text, ecc).size >= 45)
        }
    }

    @Test
    fun decodesWithZxingAtEveryEccLevel() {
        var checked = 0
        for (text in samples) for (ecc in QrCode.Ecc.values()) {
            val qr = QrCode.encode(text, ecc)
            assertEquals(0, (qr.size - 17) % 4)
            assertDecodes(qr, text, ecc)
            checked++
        }
        assertEquals(samples.size * 4, checked)
    }

    @Test
    fun pairingUrlIsSmall() {
        val qr = QrCode.encode(pairingUrl)
        assertEquals(29, qr.size) // 39 bytes: version 3-M (42-byte capacity), 29x29 modules.
        assertDecodes(qr, pairingUrl, QrCode.Ecc.MEDIUM)
    }

    /** Every version and level at exactly its byte capacity (per ZXing's tables), then one byte more. */
    @Test
    fun everyVersionAndLevelAtCapacity() {
        val random = Random(7)
        for (version in 1..40) for (ecc in QrCode.Ecc.values()) {
            val v = Version.getVersionForNumber(version)
            val dataCodewords = v.totalCodewords - v.getECBlocksForLevel(zxingLevel(ecc)).totalECCodewords
            val capacity = (dataCodewords * 8 - 4 - Mode.BYTE.getCharacterCountBits(v)) / 8
            val text = randomText(capacity, random)
            val qr = QrCode.encode(text, ecc)
            assertEquals("v$version $ecc", 17 + 4 * version, qr.size)
            assertDecodes(qr, text, ecc)
            assertSameAsZxing(qr, text, ecc)
            if (version < 40) {
                assertEquals("v$version $ecc +1 byte", 21 + 4 * version, QrCode.encode(text + "x", ecc).size)
            } else {
                assertThrows { QrCode.encode(text + "x", ecc) }
            }
        }
    }

    /**
     * For ASCII text that ZXing also puts in byte mode (it switches to numeric/alphanumeric mode when it can),
     * both encoders produce the same bit stream, so with the same mask the matrices must match exactly.
     */
    @Test
    fun matchesZxingEncoderModuleForModule() {
        val byteModeAscii = samples.filter { s -> s.all { it.code < 128 } && (s.isEmpty() || s.any { it !in QR_ALPHANUMERIC }) }
        assertEquals(listOf("", "a", pairingUrl), byteModeAscii.take(3))
        for (text in byteModeAscii) for (ecc in QrCode.Ecc.values()) {
            assertSameAsZxing(QrCode.encode(text, ecc), text, ecc)
        }
    }

    @Test
    fun tooLongThrows() {
        QrCode.encode("a".repeat(2953), QrCode.Ecc.LOW)
        assertThrows { QrCode.encode("a".repeat(2954), QrCode.Ecc.LOW) }
        QrCode.encode("a".repeat(1273), QrCode.Ecc.HIGH)
        assertThrows { QrCode.encode("a".repeat(1274), QrCode.Ecc.HIGH) }
    }

    @Test
    fun svgOutput() {
        val qr = QrCode.encode(pairingUrl)
        val svg = qr.toSvg()
        assertTrue(svg.startsWith("<svg"))
        assertTrue(svg.contains("viewBox=\"0 0 ${qr.size + 8} ${qr.size + 8}\""))
        assertTrue(svg.contains("shape-rendering=\"crispEdges\""))
        assertTrue(svg.contains("fill=\"#000000\"") && svg.contains("fill=\"#ffffff\""))
        assertSvgMatches(qr, svg, 4)

        val custom = qr.toSvg(border = 2, dark = "#123456", light = "#abcdef")
        assertTrue(custom.contains("viewBox=\"0 0 ${qr.size + 4} ${qr.size + 4}\""))
        assertTrue(custom.contains("fill=\"#123456\"") && custom.contains("fill=\"#abcdef\""))
        assertSvgMatches(qr, custom, 2)
    }

    // --- helpers ---

    private fun assertDecodes(qr: QrCode, text: String, ecc: QrCode.Ecc) {
        val result = decode(qr)
        assertEquals("decoded text (${text.length} chars, $ecc)", text, result.text)
        assertEquals(zxingLevel(ecc).name, result.resultMetadata[ResultMetadataType.ERROR_CORRECTION_LEVEL])
        // Zero corrections means the Reed–Solomon codewords are exactly right, not merely recoverable.
        assertEquals("errors corrected", 0, result.resultMetadata[ResultMetadataType.ERRORS_CORRECTED])
    }

    /** Renders with a 4-module quiet zone at 4 px per module and decodes like a scanner would. */
    private fun decode(qr: QrCode, border: Int = 4, scale: Int = 4): Result {
        val dim = (qr.size + border * 2) * scale
        val pixels = IntArray(dim * dim) { i ->
            val x = i % dim / scale - border
            val y = i / dim / scale - border
            val dark = x in 0 until qr.size && y in 0 until qr.size && qr[x, y]
            if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(dim, dim, pixels)))
        // No CHARACTER_SET hint: like a phone scanner, ZXing has to recognise the UTF-8 bytes itself.
        return QRCodeReader().decode(bitmap, mapOf(DecodeHintType.PURE_BARCODE to true))
    }

    private fun assertSameAsZxing(qr: QrCode, text: String, ecc: QrCode.Ecc) {
        val version = (qr.size - 17) / 4
        val matching = (0 until 8).filter { mask ->
            val hints = mapOf(EncodeHintType.QR_VERSION to version, EncodeHintType.QR_MASK_PATTERN to mask)
            val m = Encoder.encode(text, zxingLevel(ecc), hints).matrix
            m.width == qr.size && (0 until qr.size).all { y -> (0 until qr.size).all { x -> (m[x, y].toInt() == 1) == qr[x, y] } }
        }
        assertEquals("ZXing masks identical to ours for \"$text\" (v$version $ecc)", 1, matching.size)
    }

    private fun assertSvgMatches(qr: QrCode, svg: String, border: Int) {
        val dark = Array(qr.size) { BooleanArray(qr.size) }
        Regex("M(\\d+),(\\d+)h(\\d+)v1h-(\\d+)z").findAll(svg).forEach { m ->
            val (x, y, w) = m.destructured
            for (dx in 0 until w.toInt()) dark[y.toInt() - border][x.toInt() - border + dx] = true
        }
        for (y in 0 until qr.size) for (x in 0 until qr.size) assertEquals("($x,$y)", qr[x, y], dark[y][x])
    }

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (e: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected IllegalArgumentException")
    }

    private fun zxingLevel(ecc: QrCode.Ecc) = when (ecc) {
        QrCode.Ecc.LOW -> ErrorCorrectionLevel.L
        QrCode.Ecc.MEDIUM -> ErrorCorrectionLevel.M
        QrCode.Ecc.QUARTILE -> ErrorCorrectionLevel.Q
        QrCode.Ecc.HIGH -> ErrorCorrectionLevel.H
    }

    /** Printable ASCII that always contains lowercase letters, so ZXing's encoder also picks byte mode. */
    private fun randomText(length: Int, random: Random): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 /:#=?&.-_"
        return String(CharArray(length) { if (it % 8 == 0) 'q' else chars[random.nextInt(chars.length)] })
    }

    private companion object {
        const val QR_ALPHANUMERIC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ \$%*+-./:"
    }
}
