package com.inspirepanel.ble.ble

import kotlin.math.roundToInt

/**
 * Wire frames for Inspire GDANSK / Enki proprietary BLE lighting protocol.
 * Opcode bytes are big-endian after the `00 00` prefix (matches Enki app + community reverse).
 */
object GdanskProtocol {
    fun power(on: Boolean): ByteArray =
        frame(0x1001, byteArrayOf(if (on) 0x01 else 0x00, 0x00, 0x00))

    /** [percent] 0..100 */
    fun brightness(percent: Int): ByteArray {
        val clamped = percent.coerceIn(0, 100)
        val level = ((clamped * 255.0) / 100.0).roundToInt().coerceIn(0, 255).toByte()
        return frame(0x1101, byteArrayOf(level, 0x00, 0x00))
    }

    /**
     * HS color. [hueDegrees] 0..360, [saturation] 0..1
     */
    fun hsColor(hueDegrees: Float, saturation: Float): ByteArray {
        val h = ((hueDegrees.coerceIn(0f, 360f) / 360f) * 255f).roundToInt().coerceIn(0, 255)
        var s = (saturation.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        if (s == 255) s = 254
        return frame(0x1307, byteArrayOf(h.toByte(), s.toByte(), 0x00, 0x00))
    }

    /** Color temperature in Kelvin (e.g. 2200 / 4000 / 6500). */
    fun colorTemperature(kelvin: Int): ByteArray {
        val k = kelvin.coerceIn(2000, 6500)
        val mireds = (1_000_000 / k).coerceIn(1, 65535)
        val hi = ((mireds shr 8) and 0xFF).toByte()
        val lo = (mireds and 0xFF).toByte()
        return frame(0x1201, byteArrayOf(hi, lo, 0x00, 0x00))
    }

    fun queryStatus(): ByteArray = opcodeOnly(0x1002)

    private fun frame(opcode: Int, payload: ByteArray): ByteArray {
        val opHi = ((opcode shr 8) and 0xFF).toByte()
        val opLo = (opcode and 0xFF).toByte()
        return byteArrayOf(0x00, 0x00, opHi, opLo, payload.size.toByte()) + payload
    }

    private fun opcodeOnly(opcode: Int): ByteArray {
        val opHi = ((opcode shr 8) and 0xFF).toByte()
        val opLo = (opcode and 0xFF).toByte()
        return byteArrayOf(0x00, 0x00, opHi, opLo)
    }
}
