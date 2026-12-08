package com.campus.network.core.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Automated WCAG 2.1 Level AA color contrast and scalable typography checks
 * for all shared Patriarch theme tokens.
 */
class ContrastAndTypographyA11yTest {

    private fun linearizeChannel(channel: Float): Double {
        val c = channel.toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun relativeLuminance(color: Color): Double {
        val r = linearizeChannel(color.red)
        val g = linearizeChannel(color.green)
        val b = linearizeChannel(color.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun assertAaTextContrast(label: String, fg: Color, bg: Color) {
        val ratio = contrastRatio(fg, bg)
        assertTrue(
            "$label contrast ratio %.2f:1 must be >= 4.5:1 (WCAG 2.1 AA)".format(ratio),
            ratio >= 4.5
        )
    }

    private fun assertAaNonTextContrast(label: String, fg: Color, bg: Color) {
        val ratio = contrastRatio(fg, bg)
        assertTrue(
            "$label UI boundary contrast ratio %.2f:1 must be >= 3.0:1 (WCAG 2.1 AA)".format(ratio),
            ratio >= 3.0
        )
    }

    @Test
    fun lightSurfaceTextTokensMeetWcagAa() {
        val surfaces = listOf(
            "SurfaceWhite" to SurfaceWhite,
            "SurfaceSubtle" to SurfaceSubtle,
            "SurfaceElevated" to SurfaceElevated
        )
        val inks = listOf(
            "TextPrimary" to TextPrimary,
            "TextSecondary" to TextSecondary,
            "TextMuted" to TextMuted,
            "BrandBluePrimary" to BrandBluePrimary,
            "BrandBlueAction" to BrandBlueAction,
            "BrandBlueInteractive" to BrandBlueInteractive,
            "BrandGreen" to BrandGreen,
            "AlertRed" to AlertRed,
            "BrandGoldDark" to BrandGoldDark,
            "BrandGoldText" to BrandGoldText
        )

        for ((surfaceName, surface) in surfaces) {
            for ((inkName, ink) in inks) {
                assertAaTextContrast("$inkName on $surfaceName", ink, surface)
            }
        }
    }

    @Test
    fun whiteTextOnBrandContainersMeetsWcagAa() {
        val containers = listOf(
            "BrandBluePrimary" to BrandBluePrimary,
            "BrandBlueAuth" to BrandBlueAuth,
            "BrandBlueAction" to BrandBlueAction,
            "BrandGreen" to BrandGreen,
            "AlertRed" to AlertRed
        )
        for ((name, bg) in containers) {
            assertAaTextContrast("TextWhite on $name", TextWhite, bg)
        }
    }

    @Test
    fun brandPurpleAndDarkSurfaceTokensMeetWcagAa() {
        assertAaTextContrast("TextOnPurplePrimary on LightBackground", TextOnPurplePrimary, LightBackground)
        assertAaTextContrast("TextOnPurpleSecondary on LightBackground", TextOnPurpleSecondary, LightBackground)
        assertAaTextContrast("BrandGoldText on BrandGoldSoft", BrandGoldText, BrandGoldSoft)
        assertAaTextContrast("DarkTextPrimary on DarkSurface", DarkTextPrimary, DarkSurface)
        assertAaTextContrast("DarkTextSecondary on DarkSurface", DarkTextSecondary, DarkSurface)
    }

    @Test
    fun interactiveBordersAndFocusRingsMeetNonTextContrast() {
        assertAaNonTextContrast("BorderStrong on SurfaceWhite", BorderStrong, SurfaceWhite)
        assertAaNonTextContrast("FocusRingLight on SurfaceWhite", FocusRingLight, SurfaceWhite)
        assertAaNonTextContrast("FocusRingDark on DarkSurface", FocusRingDark, DarkSurface)
    }

    @Test
    fun typographyTokensUseScalableSpAndMeetMinimumSize() {
        val styles = listOf(
            "displayLarge" to PatriarchTypography.displayLarge,
            "displayMedium" to PatriarchTypography.displayMedium,
            "headlineLarge" to PatriarchTypography.headlineLarge,
            "headlineMedium" to PatriarchTypography.headlineMedium,
            "titleLarge" to PatriarchTypography.titleLarge,
            "titleMedium" to PatriarchTypography.titleMedium,
            "titleSmall" to PatriarchTypography.titleSmall,
            "bodyLarge" to PatriarchTypography.bodyLarge,
            "bodyMedium" to PatriarchTypography.bodyMedium,
            "bodySmall" to PatriarchTypography.bodySmall,
            "labelLarge" to PatriarchTypography.labelLarge,
            "labelMedium" to PatriarchTypography.labelMedium,
            "labelSmall" to PatriarchTypography.labelSmall
        )
        for ((name, style) in styles) {
            assertTrue("$name fontSize must use sp", style.fontSize.isSp)
            assertTrue("$name fontSize ${style.fontSize.value}sp must be >= 12sp", style.fontSize.value >= 12f)
            assertTrue("$name lineHeight must use sp", style.lineHeight.isSp)
        }
    }
}
