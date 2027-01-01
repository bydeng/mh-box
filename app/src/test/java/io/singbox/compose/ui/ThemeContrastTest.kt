package io.singbox.compose.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    @Test
    fun lightThemeSemanticTextMeetsReadableContrast() {
        val colors = LightSemanticColors
        val backgrounds = listOf(
            "background" to Color(0xFFEBE6DE),
            "surface" to Color(0xFFF8F5F0),
            "surfaceVariant" to Color(0xFFEEE9E1),
        )
        val foregrounds = listOf(
            "sage" to colors.sage,
            "rose" to colors.rose,
            "blue" to colors.blue,
            "sand" to colors.sand,
            "warmGray" to colors.warmGray,
            "muted" to colors.muted,
            "subtle" to colors.subtle,
        )
        foregrounds.forEach { (name, foreground) ->
            backgrounds.forEach { (backgroundName, background) ->
                assertContrast(name, foreground, backgroundName, background)
            }
        }
        assertContrast("sage on sageSoft", colors.sage, "sageSoft", colors.sageSoft)
        assertContrast("rose on roseSoft", colors.rose, "roseSoft", colors.roseSoft)
        assertContrast("blue on blueSoft", colors.blue, "blueSoft", colors.blueSoft)
        assertContrast("sand on sandSoft", colors.sand, "sandSoft", colors.sandSoft)
    }

    @Test
    fun darkThemeSemanticTextMeetsReadableContrast() {
        val colors = DarkSemanticColors
        val backgrounds = listOf(
            "background" to Color(0xFF111821),
            "surface" to Color(0xFF1A2430),
            "surfaceVariant" to Color(0xFF263442),
        )
        val foregrounds = listOf(
            "sage" to colors.sage,
            "rose" to colors.rose,
            "blue" to colors.blue,
            "sand" to colors.sand,
            "warmGray" to colors.warmGray,
            "muted" to colors.muted,
            "subtle" to colors.subtle,
        )
        foregrounds.forEach { (name, foreground) ->
            backgrounds.forEach { (backgroundName, background) ->
                assertContrast(name, foreground, backgroundName, background)
            }
        }
        assertContrast("sage on sageSoft", colors.sage, "sageSoft", colors.sageSoft)
        assertContrast("rose on roseSoft", colors.rose, "roseSoft", colors.roseSoft)
        assertContrast("blue on blueSoft", colors.blue, "blueSoft", colors.blueSoft)
        assertContrast("sand on sandSoft", colors.sand, "sandSoft", colors.sandSoft)
    }

    @Test
    fun primaryButtonForegroundsRemainReadableInBothThemes() {
        assertContrast(
            "light onPrimary",
            Color(0xFFF8FBF8),
            "light primary",
            MorandiPalette.Sage,
        )
        assertContrast(
            "dark onPrimary",
            Color(0xFF132331),
            "dark primary",
            Color(0xFF9DBBD3),
        )
    }

    @Test
    fun inputOutlinesStayVisibleAgainstBothSurfaces() {
        val checks = listOf(
            Triple(Color(0xFF858078), Color(0xFFEBE6DE), "light outline on background"),
            Triple(Color(0xFF858078), Color(0xFFF8F5F0), "light outline on surface"),
            Triple(Color(0xFF587087), Color(0xFF111821), "dark outline on background"),
            Triple(Color(0xFF587087), Color(0xFF1A2430), "dark outline on surface"),
        )
        checks.forEach { (outline, background, label) ->
            val ratio = contrast(outline, background)
            assertTrue("$label: ${"%.2f".format(ratio)} < 3.0", ratio >= 3.0)
        }
    }

    @Test
    fun homePowerIconStaysVisibleOnLightAndDarkGradients() {
        val gradients = listOf(
            Color(0xFF628D78) to "light connected start",
            Color(0xFF345F4E) to "light connected end",
            Color(0xFF6288A3) to "dark connected start",
            Color(0xFF365E79) to "dark connected end",
            Color(0xFF667788) to "dark disconnected start",
            Color(0xFF4B5E73) to "dark disconnected end",
        )
        gradients.forEach { (background, label) ->
            val ratio = contrast(Color.White, background)
            assertTrue("$label: ${"%.2f".format(ratio)} < 3.0", ratio >= 3.0)
        }
        assertTrue(contrast(Color.White, MorandiPalette.WarmGray) >= 3.0)
        assertTrue(contrast(Color.White, LightSemanticColors.muted) >= 3.0)
    }

    @Test
    fun surfaceContainerRolesKeepThemeTextReadableInBothThemes() {
        val themes = listOf(
            "light" to LightColors,
            "dark" to DarkColors,
        )
        themes.forEach { (themeName, scheme) ->
            val containers = listOf(
                "surfaceContainerLowest" to scheme.surfaceContainerLowest,
                "surfaceContainerLow" to scheme.surfaceContainerLow,
                "surfaceContainer" to scheme.surfaceContainer,
                "surfaceContainerHigh" to scheme.surfaceContainerHigh,
                "surfaceContainerHighest" to scheme.surfaceContainerHighest,
            )
            val textRoles = listOf(
                "onSurface" to scheme.onSurface,
                "onSurfaceVariant" to scheme.onSurfaceVariant,
                "primary" to scheme.primary,
                "secondary" to scheme.secondary,
                "tertiary" to scheme.tertiary,
                "error" to scheme.error,
            )
            containers.forEach { (containerName, container) ->
                textRoles.forEach { (roleName, roleColor) ->
                    assertContrast(
                        "$themeName $roleName",
                        roleColor,
                        containerName,
                        container,
                    )
                }
            }
        }
    }

    @Test
    fun semanticTextStaysReadableOnSurfaceContainerHigh() {
        val cases = listOf(
            Triple("light", LightSemanticColors, LightColors.surfaceContainerHigh),
            Triple("dark", DarkSemanticColors, DarkColors.surfaceContainerHigh),
        )
        cases.forEach { (themeName, colors, container) ->
            val foregrounds = listOf(
                "sage" to colors.sage,
                "rose" to colors.rose,
                "blue" to colors.blue,
                "sand" to colors.sand,
                "warmGray" to colors.warmGray,
                "muted" to colors.muted,
                "subtle" to colors.subtle,
            )
            foregrounds.forEach { (name, foreground) ->
                assertContrast(
                    "$themeName $name on surfaceContainerHigh",
                    foreground,
                    "surfaceContainerHigh",
                    container,
                )
            }
        }
    }

    @Test
    fun errorAndErrorContainerPairsMeetReadableContrastInBothThemes() {
        val themes = listOf(
            "light" to LightColors,
            "dark" to DarkColors,
        )
        themes.forEach { (themeName, scheme) ->
            assertContrast(
                "$themeName onError",
                scheme.onError,
                "error",
                scheme.error,
            )
            assertContrast(
                "$themeName onErrorContainer",
                scheme.onErrorContainer,
                "errorContainer",
                scheme.errorContainer,
            )
            assertContrast(
                "$themeName error",
                scheme.error,
                "errorContainer",
                scheme.errorContainer,
            )
            assertContrast(
                "$themeName error",
                scheme.error,
                "surface",
                scheme.surface,
            )
            assertContrast(
                "$themeName error",
                scheme.error,
                "surfaceContainerHigh",
                scheme.surfaceContainerHigh,
            )
        }
    }

    @Test
    fun skyLavenderThemesMeetReadableContrast() {
        val schemes = listOf(
            "sky light" to SkyLightColors,
            "sky dark" to SkyDarkColors,
        )
        schemes.forEach { (name, scheme) ->
            assertContrast("$name onBackground", scheme.onBackground, "background", scheme.background)
            assertContrast("$name onSurface", scheme.onSurface, "surface", scheme.surface)
            assertContrast("$name onSurfaceVariant", scheme.onSurfaceVariant, "surface", scheme.surface)
            assertContrast("$name onPrimary", scheme.onPrimary, "primary", scheme.primary)
            assertContrast("$name primary", scheme.primary, "surface", scheme.surface)
            assertContrast("$name secondary", scheme.secondary, "surface", scheme.surface)
            assertContrast("$name error", scheme.error, "surface", scheme.surface)
            assertContrast("$name onError", scheme.onError, "error", scheme.error)
        }
        assertContrast(
            "sky light white on indigoStart",
            Color.White,
            "indigoStart",
            SkyLightPalette.indigoStart,
        )
        assertContrast(
            "sky light white on indigoEnd",
            Color.White,
            "indigoEnd",
            SkyLightPalette.indigoEnd,
        )
        assertContrast(
            "sky dark white on indigoStart",
            Color.White,
            "indigoStart",
            SkyDarkPalette.indigoStart,
        )
        assertContrast(
            "sky dark white on indigoEnd",
            Color.White,
            "indigoEnd",
            SkyDarkPalette.indigoEnd,
        )
    }

    private fun assertContrast(
        foregroundName: String,
        foreground: Color,
        backgroundName: String,
        background: Color,
    ) {
        val ratio = contrast(foreground, background)
        assertTrue(
            "$foregroundName on $backgroundName: ${"%.2f".format(ratio)} < 4.5",
            ratio >= 4.5,
        )
    }

    private fun contrast(first: Color, second: Color): Double {
        val firstLuminance = luminance(first)
        val secondLuminance = luminance(second)
        return (max(firstLuminance, secondLuminance) + 0.05) /
            (min(firstLuminance, secondLuminance) + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val normalized = value.toDouble()
            return if (normalized <= 0.03928) {
                normalized / 12.92
            } else {
                ((normalized + 0.055) / 1.055).pow(2.4)
            }
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }
}
