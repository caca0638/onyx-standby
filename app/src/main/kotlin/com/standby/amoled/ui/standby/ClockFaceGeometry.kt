package com.standby.amoled.ui.standby

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class OrbitalAngles(
    val hourSweepDeg: Float,
    val minuteSweepDeg: Float,
    val secondAngleDeg: Float?
)

/**
 * Precomputed zero-allocation lookup tables and pure geometry rules for flagship AMOLED clock faces.
 */
object ClockFaceGeometry {

    const val DOT_MATRIX_COLS = 5
    const val DOT_MATRIX_ROWS = 7

    // 60-minute unit circle LUT (index 0 = 12 o'clock / -90 deg)
    val ANALOG_TICK_COS: FloatArray = FloatArray(60) { i ->
        cos((i * 6.0 - 90.0) * (PI / 180.0)).toFloat()
    }
    val ANALOG_TICK_SIN: FloatArray = FloatArray(60) { i ->
        sin((i * 6.0 - 90.0) * (PI / 180.0)).toFloat()
    }

    /**
     * Hand-crafted 5x7 rounded LED dot-matrix bitmasks for digits 0..9.
     * Bit 4 = leftmost column, bit 0 = rightmost column.
     */
    private val DOT_MATRIX_DIGITS: Array<IntArray> = arrayOf(
        // 0
        intArrayOf(0b01110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110),
        // 1
        intArrayOf(0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110),
        // 2
        intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111),
        // 3
        intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b00001, 0b10001, 0b01110),
        // 4
        intArrayOf(0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010),
        // 5
        intArrayOf(0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110),
        // 6
        intArrayOf(0b01110, 0b10000, 0b11110, 0b10001, 0b10001, 0b10001, 0b01110),
        // 7
        intArrayOf(0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000),
        // 8
        intArrayOf(0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110),
        // 9
        intArrayOf(0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00001, 0b01110)
    )

    /**
     * Standard 7-segment display bitmasks for digits 0..9:
     * bit 0 (a) = top, bit 1 (b) = top-right, bit 2 (c) = bottom-right,
     * bit 3 (d) = bottom, bit 4 (e) = bottom-left, bit 5 (f) = top-left, bit 6 (g) = middle.
     */
    const val SEG_A = 1 shl 0
    const val SEG_B = 1 shl 1
    const val SEG_C = 1 shl 2
    const val SEG_D = 1 shl 3
    const val SEG_E = 1 shl 4
    const val SEG_F = 1 shl 5
    const val SEG_G = 1 shl 6

    private val SEVEN_SEGMENT_MASKS: IntArray = intArrayOf(
        SEG_A or SEG_B or SEG_C or SEG_D or SEG_E or SEG_F, // 0
        SEG_B or SEG_C, // 1
        SEG_A or SEG_B or SEG_D or SEG_E or SEG_G, // 2
        SEG_A or SEG_B or SEG_C or SEG_D or SEG_G, // 3
        SEG_B or SEG_C or SEG_F or SEG_G, // 4
        SEG_A or SEG_C or SEG_D or SEG_F or SEG_G, // 5
        SEG_A or SEG_C or SEG_D or SEG_E or SEG_F or SEG_G, // 6
        SEG_A or SEG_B or SEG_C, // 7
        SEG_A or SEG_B or SEG_C or SEG_D or SEG_E or SEG_F or SEG_G, // 8
        SEG_A or SEG_B or SEG_C or SEG_D or SEG_F or SEG_G // 9
    )

    fun dotMatrixGridForDigit(digit: Int): IntArray {
        return DOT_MATRIX_DIGITS[digit.coerceIn(0, 9)]
    }

    fun isDotActive(digit: Int, row: Int, col: Int): Boolean {
        if (row !in 0 until DOT_MATRIX_ROWS || col !in 0 until DOT_MATRIX_COLS) return false
        val mask = dotMatrixGridForDigit(digit)[row]
        val bit = (DOT_MATRIX_COLS - 1) - col
        return ((mask shr bit) and 1) == 1
    }

    fun sevenSegmentMaskForDigit(digit: Int): Int {
        return SEVEN_SEGMENT_MASKS[digit.coerceIn(0, 9)]
    }

    fun orbitalAngles(
        hour24: Int,
        minute: Int,
        second: Int,
        use24Hour: Boolean,
        showSeconds: Boolean
    ): OrbitalAngles {
        val minuteProgress = (minute + if (showSeconds) second / 60f else 0f) / 60f
        val hourProgress = if (use24Hour) {
            ((hour24 % 24) + minute / 60f) / 24f
        } else {
            ((hour24 % 12) + minute / 60f) / 12f
        }
        val secondDeg = if (showSeconds) (second * 6f - 90f) else null
        return OrbitalAngles(
            hourSweepDeg = (hourProgress * 360f).coerceIn(4f, 360f),
            minuteSweepDeg = (minuteProgress * 360f).coerceIn(4f, 360f),
            secondAngleDeg = secondDeg
        )
    }
}
