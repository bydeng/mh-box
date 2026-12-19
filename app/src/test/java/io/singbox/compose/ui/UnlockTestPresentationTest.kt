package io.singbox.compose.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.singbox.compose.data.UnlockState

class UnlockTestPresentationTest {
    @Test
    fun onlyPassedResultsGetGreenBordersInBothThemes() {
        val light = unlockResultBorderColor(UnlockState.YES, testing = false, dark = false)!!
        val dark = unlockResultBorderColor(UnlockState.YES, testing = false, dark = true)!!

        assertEquals(Color(0xFF2E7A54), light)
        assertEquals(Color(0xFF7BC69D), dark)
        assertTrue("light success border should be green", light.red < light.green && light.blue < light.green)
        assertTrue("dark success border should be green", dark.red < dark.green && dark.blue < dark.green)
    }

    @Test
    fun unsupportedAndFailedResultsGetRedBordersInBothThemes() {
        for (state in listOf(UnlockState.NO, UnlockState.FAILED)) {
            for (dark in listOf(false, true)) {
                val color = unlockResultBorderColor(state, testing = false, dark = dark)!!
                assertTrue("$state dark=$dark should be red", color.red > color.green && color.red > color.blue)
            }
        }
        assertEquals(
            Color(0xFFA94747),
            unlockResultBorderColor(UnlockState.FAILED, testing = false, dark = false),
        )
        assertEquals(
            Color(0xFFF08C8C),
            unlockResultBorderColor(UnlockState.NO, testing = false, dark = true),
        )
    }

    @Test
    fun nonTerminalAndRetestingStatesKeepTheNeutralBorder() {
        val neutral = listOf(
            UnlockState.PENDING,
            UnlockState.TESTING,
            UnlockState.RISKY,
            UnlockState.SOON,
        )
        for (state in neutral) {
            for (dark in listOf(false, true)) {
                assertNull(unlockResultBorderColor(state, testing = false, dark = dark))
            }
        }
        assertNull(unlockResultBorderColor(UnlockState.YES, testing = true, dark = false))
        assertNull(unlockResultBorderColor(UnlockState.FAILED, testing = true, dark = true))
    }

    @Test
    fun resultBordersMeetNonTextContrastAgainstCardSurfaces() {
        val backgrounds = mapOf(
            false to Color(0xFFF8F5F0),
            true to Color(0xFF1A2430),
        )
        for (state in listOf(UnlockState.YES, UnlockState.NO, UnlockState.FAILED)) {
            for ((dark, background) in backgrounds) {
                val border = unlockResultBorderColor(state, testing = false, dark = dark)!!
                val ratio = contrast(border, background)
                assertTrue("$state dark=$dark contrast ${"%.2f".format(ratio)} < 3.0", ratio >= 3.0)
            }
        }
    }

    private fun contrast(first: Color, second: Color): Double {
        val brighter = max(luminance(first), luminance(second))
        val darker = min(luminance(first), luminance(second))
        return (brighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val normalized = value.toDouble()
            return if (normalized <= 0.04045) {
                normalized / 12.92
            } else {
                ((normalized + 0.055) / 1.055).pow(2.4)
            }
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }
}
