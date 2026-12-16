package com.mappscreen.tvlauncher.util

import kotlin.math.abs
import kotlin.math.max

/**
 * Self-contained QR Code encoder (ISO/IEC 18004): byte mode, UTF-8 text, versions 1..40.
 *
 * Follows the structure of Nayuki's "QR Code generator": pack the data codewords, split them into
 * blocks with Reed–Solomon ECC and interleave, draw the function patterns (finders, separators,
 * timing, alignment, dark module, format and version info), place the data in zigzag order, then
 * try all 8 masks and keep the one with the lowest penalty score.
 *
 * Pure Kotlin with no android.* classes, so it also runs in plain JVM unit tests.
 */
class QrCode private constructor(val size: Int, private val modules: Array<BooleanArray>) {

    enum class Ecc { LOW, MEDIUM, QUARTILE, HIGH }

    /** true = dark module. x = column, y = row, 0 until size (anything outside reads as light). */
    operator fun get(x: Int, y: Int): Boolean = x in 0 until size && y in 0 until size && modules[y][x]

    /** Standalone SVG (viewBox in modules, shape-rendering crispEdges), quiet zone of [border] modules. */
    fun toSvg(border: Int = 4, dark: String = "#000000", light: String = "#ffffff"): String {
        require(border >= 0) { "border must be >= 0" }
        val dim = size + border * 2
        val path = StringBuilder()
        for (y in 0 until size) {
            var x = 0
            while (x < size) {
                if (!modules[y][x]) { x++; continue }
                val start = x
                while (x < size && modules[y][x]) x++
                if (path.isNotEmpty()) path.append(' ')
                path.append("M${start + border},${y + border}h${x - start}v1h-${x - start}z")
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $dim $dim\" shape-rendering=\"crispEdges\">" +
            "<rect width=\"$dim\" height=\"$dim\" fill=\"$light\"/><path d=\"$path\" fill=\"$dark\"/></svg>"
    }

    /** Mutable working state for one symbol. [isFunction] marks modules that data and masks must not touch. */
    private class Builder(private val version: Int, private val ecc: Ecc) {
        private val size = version * 4 + 17
        private val modules = Array(size) { BooleanArray(size) }
        private val isFunction = Array(size) { BooleanArray(size) }

        fun build(data: ByteArray): QrCode {
            drawFunctionPatterns()
            drawCodewords(addEccAndInterleave(dataCodewords(data, version, ecc)))
            var bestMask = 0
            var minPenalty = Int.MAX_VALUE
            for (mask in 0 until 8) {
                applyMask(mask)
                drawFormatBits(mask)
                val penalty = penaltyScore()
                if (penalty < minPenalty) { bestMask = mask; minPenalty = penalty }
                applyMask(mask) // XOR is its own inverse
            }
            applyMask(bestMask)
            drawFormatBits(bestMask)
            return QrCode(size, modules)
        }

        private fun setFunction(x: Int, y: Int, dark: Boolean) {
            modules[y][x] = dark
            isFunction[y][x] = true
        }

        private fun drawFunctionPatterns() {
            for (i in 0 until size) { // Timing patterns
                setFunction(6, i, i % 2 == 0)
                setFunction(i, 6, i % 2 == 0)
            }
            drawFinder(3, 3)
            drawFinder(size - 4, 3)
            drawFinder(3, size - 4)
            val align = alignmentPositions(version)
            val last = align.size - 1
            for (i in align.indices) for (j in align.indices) {
                // The three corners already hold finder patterns.
                if (!(i == 0 && j == 0 || i == 0 && j == last || i == last && j == 0)) drawAlignment(align[i], align[j])
            }
            drawFormatBits(0) // Reserves the area; the real bits are drawn once the mask is chosen.
            drawVersion()
        }

        /** 7x7 finder centred at (x, y) plus its light separator ring (clipped at the edges). */
        private fun drawFinder(x: Int, y: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val xx = x + dx
                val yy = y + dy
                val dist = max(abs(dx), abs(dy))
                if (xx in 0 until size && yy in 0 until size) setFunction(xx, yy, dist != 2 && dist != 4)
            }
        }

        private fun drawAlignment(x: Int, y: Int) {
            for (dy in -2..2) for (dx in -2..2) setFunction(x + dx, y + dy, max(abs(dx), abs(dy)) != 1)
        }

        /** 15-bit format info (ECC level + mask, BCH(15,5), XOR 0x5412) in both copies, plus the dark module. */
        private fun drawFormatBits(mask: Int) {
            val data = FORMAT_BITS[ecc.ordinal] shl 3 or mask
            var rem = data
            repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
            val bits = (data shl 10 or rem) xor 0x5412
            for (i in 0..5) setFunction(8, i, bit(bits, i))
            setFunction(8, 7, bit(bits, 6))
            setFunction(8, 8, bit(bits, 7))
            setFunction(7, 8, bit(bits, 8))
            for (i in 9 until 15) setFunction(14 - i, 8, bit(bits, i))
            for (i in 0 until 8) setFunction(size - 1 - i, 8, bit(bits, i))
            for (i in 8 until 15) setFunction(8, size - 15 + i, bit(bits, i))
            setFunction(8, size - 8, true)
        }

        /** 18-bit version info (BCH(18,6)), two 6x3 blocks next to the top-right and bottom-left finders. */
        private fun drawVersion() {
            if (version < 7) return
            var rem = version
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val bits = version shl 12 or rem
            for (i in 0 until 18) {
                val a = size - 11 + i % 3
                val b = i / 3
                setFunction(a, b, bit(bits, i))
                setFunction(b, a, bit(bits, i))
            }
        }

        /** Splits the data into blocks, appends each block's Reed–Solomon ECC and interleaves them. */
        private fun addEccAndInterleave(data: ByteArray): ByteArray {
            val numBlocks = NUM_BLOCKS[ecc.ordinal][version]
            val eccLen = ECC_PER_BLOCK[ecc.ordinal][version]
            val rawCodewords = rawDataModules(version) / 8
            val numShortBlocks = numBlocks - rawCodewords % numBlocks
            val shortLen = rawCodewords / numBlocks // Data + ECC length of a short block
            val divisor = rsDivisor(eccLen)
            var k = 0
            val blocks = Array(numBlocks) { i ->
                val dataLen = shortLen - eccLen + if (i < numShortBlocks) 0 else 1
                // Short blocks keep one unused slot before their ECC so all blocks line up.
                val block = ByteArray(shortLen + 1)
                data.copyInto(block, 0, k, k + dataLen)
                rsRemainder(data, k, dataLen, divisor).copyInto(block, block.size - eccLen)
                k += dataLen
                block
            }
            val result = ByteArray(rawCodewords)
            var n = 0
            for (i in 0..shortLen) for (j in 0 until numBlocks) {
                if (i != shortLen - eccLen || j >= numShortBlocks) result[n++] = blocks[j][i]
            }
            return result
        }

        /** Zigzag placement: two-column strips from the right, alternating up and down, skipping column 6. */
        private fun drawCodewords(data: ByteArray) {
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                val upward = (right + 1) and 2 == 0
                for (vert in 0 until size) for (j in 0..1) {
                    val x = right - j
                    val y = if (upward) size - 1 - vert else vert
                    if (!isFunction[y][x] && i < data.size * 8) {
                        modules[y][x] = bit(data[i ushr 3].toInt(), 7 - (i and 7))
                        i++
                    }
                }
                right -= 2
            }
            // Any remainder bits stay light (0) and get masked like data.
        }

        private fun applyMask(mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (invert && !isFunction[y][x]) modules[y][x] = !modules[y][x]
            }
        }

        /** Standard penalty: runs (N1), 2x2 blocks (N2), finder-like patterns (N3), dark/light balance (N4). */
        private fun penaltyScore(): Int {
            var result = 0
            for (y in 0 until size) result += linePenalty { modules[y][it] }
            for (x in 0 until size) result += linePenalty { modules[it][x] }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = modules[y][x]
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) result += 3
            }
            val dark = modules.sumOf { row -> row.count { it } }
            val total = size * size
            // Smallest k >= 0 such that the dark share lies within (45 - 5k)%..(55 + 5k)%.
            val k = (abs(dark * 20 - total * 10) + total - 1) / total - 1
            return result + k * 10
        }

        /** Runs of 5+ equal modules, and 1:1:3:1:1 finder-like patterns with 4 light modules on one side. */
        private inline fun linePenalty(at: (Int) -> Boolean): Int {
            var result = 0
            var runColor = false
            var runLen = 0
            val history = IntArray(7)
            for (i in 0 until size) {
                val c = at(i)
                if (c == runColor) {
                    runLen++
                    if (runLen == 5) result += 3 else if (runLen > 5) result++
                } else {
                    addRun(runLen, history)
                    if (!runColor) result += finderLike(history) * 40
                    runColor = c
                    runLen = 1
                }
            }
            if (runColor) { addRun(runLen, history); runLen = 0 }
            addRun(runLen + size, history) // The quiet zone extends the final light run.
            return result + finderLike(history) * 40
        }

        private fun addRun(runLen: Int, history: IntArray) {
            // The quiet zone extends the first light run.
            val len = if (history[0] == 0) runLen + size else runLen
            history.copyInto(history, 1, 0, history.size - 1)
            history[0] = len
        }

        private fun finderLike(h: IntArray): Int {
            val n = h[1]
            val core = n > 0 && h[2] == n && h[3] == n * 3 && h[4] == n && h[5] == n
            return (if (core && h[0] >= n * 4 && h[6] >= n) 1 else 0) +
                (if (core && h[6] >= n * 4 && h[0] >= n) 1 else 0)
        }
    }

    companion object {
        /** Byte mode, UTF-8. Smallest version (1..40) that fits; best mask chosen by the standard penalty rules. Throws IllegalArgumentException if the text does not fit. */
        fun encode(text: String, ecc: Ecc = Ecc.MEDIUM): QrCode {
            val data = text.toByteArray(Charsets.UTF_8)
            for (version in 1..40) {
                val countBits = if (version <= 9) 8 else 16
                if (data.size < (1 shl countBits) && 4 + countBits + data.size * 8 <= numDataCodewords(version, ecc) * 8) {
                    return Builder(version, ecc).build(data)
                }
            }
            throw IllegalArgumentException("Text too long for a QR code: ${data.size} bytes at ECC $ecc")
        }

        /** Format-info code of each [Ecc] (by ordinal): L=01, M=00, Q=11, H=10. */
        private val FORMAT_BITS = intArrayOf(1, 0, 3, 2)

        // Indexed [ecc.ordinal][version]; index 0 is unused.
        private val ECC_PER_BLOCK = arrayOf(
            intArrayOf(-1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
            intArrayOf(-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28),
            intArrayOf(-1, 13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
            intArrayOf(-1, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
        )
        private val NUM_BLOCKS = arrayOf(
            intArrayOf(-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25),
            intArrayOf(-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49),
            intArrayOf(-1, 1, 1, 2, 2, 4, 4, 6, 6, 8, 8, 8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68),
            intArrayOf(-1, 1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81),
        )

        private fun bit(value: Int, i: Int): Boolean = (value ushr i) and 1 != 0

        /** Modules available for data + ECC (everything except function patterns and format/version info). */
        private fun rawDataModules(version: Int): Int {
            var result = (16 * version + 128) * version + 64
            if (version >= 2) {
                val numAlign = version / 7 + 2
                result -= (25 * numAlign - 10) * numAlign - 55
                if (version >= 7) result -= 36
            }
            return result
        }

        private fun numDataCodewords(version: Int, ecc: Ecc): Int =
            rawDataModules(version) / 8 - ECC_PER_BLOCK[ecc.ordinal][version] * NUM_BLOCKS[ecc.ordinal][version]

        /** Mode 0100 (byte), character count, data, terminator, then 0xEC/0x11 padding up to the capacity. */
        private fun dataCodewords(data: ByteArray, version: Int, ecc: Ecc): ByteArray {
            val capacity = numDataCodewords(version, ecc)
            val out = ByteArray(capacity)
            var bitLen = 0
            fun append(value: Int, len: Int) {
                for (i in len - 1 downTo 0) {
                    if (bit(value, i)) out[bitLen ushr 3] = (out[bitLen ushr 3].toInt() or (0x80 ushr (bitLen and 7))).toByte()
                    bitLen++
                }
            }
            append(0b0100, 4)
            append(data.size, if (version <= 9) 8 else 16)
            for (b in data) append(b.toInt() and 0xFF, 8)
            // Terminator (up to 4 zero bits) and zero bits up to the byte boundary are already in place.
            var pos = (minOf(bitLen + 4, capacity * 8) + 7) / 8
            var pad = 0xEC
            while (pos < capacity) {
                out[pos++] = pad.toByte()
                pad = pad xor (0xEC xor 0x11)
            }
            return out
        }

        /** Alignment pattern centre coordinates (same list for rows and columns). */
        private fun alignmentPositions(version: Int): IntArray {
            if (version == 1) return IntArray(0)
            val num = version / 7 + 2
            val step = (version * 8 + num * 3 + 5) / (num * 4 - 4) * 2
            val result = IntArray(num)
            result[0] = 6
            var pos = version * 4 + 10 // size - 7
            for (i in num - 1 downTo 1) { result[i] = pos; pos -= step }
            return result
        }

        // Reed–Solomon over GF(2^8) with the primitive polynomial x^8 + x^4 + x^3 + x^2 + 1 (0x11D).

        private fun gfMul(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) {
                z = (z shl 1) xor ((z ushr 7) * 0x11D)
                z = z xor (((y ushr i) and 1) * x)
            }
            return z
        }

        /** Generator polynomial (x - a^0)(x - a^1)...(x - a^(degree-1)), leading 1 omitted, highest power first. */
        private fun rsDivisor(degree: Int): IntArray {
            val result = IntArray(degree)
            result[degree - 1] = 1
            var root = 1
            for (i in 0 until degree) {
                for (j in 0 until degree) {
                    result[j] = gfMul(result[j], root)
                    if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
                }
                root = gfMul(root, 0x02)
            }
            return result
        }

        private fun rsRemainder(data: ByteArray, offset: Int, len: Int, divisor: IntArray): ByteArray {
            val result = IntArray(divisor.size)
            for (idx in offset until offset + len) {
                val factor = (data[idx].toInt() and 0xFF) xor result[0]
                result.copyInto(result, 0, 1)
                result[result.size - 1] = 0
                for (i in result.indices) result[i] = result[i] xor gfMul(divisor[i], factor)
            }
            return ByteArray(result.size) { result[it].toByte() }
        }
    }
}
