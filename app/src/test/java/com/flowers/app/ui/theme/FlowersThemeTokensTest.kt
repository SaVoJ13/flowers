package com.flowers.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class FlowersThemeTokensTest {

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = foreground.luminance().toDouble()
        val l2 = background.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun lightColorSchemeMatchesD3Tokens() {
        assertEquals(Color(0xFF2E7D32), FlowersLightColorScheme.primary)
        assertEquals(Color(0xFFFFFFFF), FlowersLightColorScheme.onPrimary)
        assertEquals(Color(0xFFE8F3E8), FlowersLightColorScheme.primaryContainer)
        assertEquals(Color(0xFF1B5E20), FlowersLightColorScheme.onPrimaryContainer)
        assertEquals(Color(0xFFFBFDF7), FlowersLightColorScheme.background)
        assertEquals(Color(0xFFFFFFFF), FlowersLightColorScheme.surface)
        assertEquals(Color(0xFFEEF3EC), FlowersLightColorScheme.surfaceVariant)
        assertEquals(Color(0xFF191C19), FlowersLightColorScheme.onBackground)
        assertEquals(Color(0xFF424940), FlowersLightColorScheme.onSurfaceVariant)
        assertEquals(Color(0xFF727970), FlowersLightColorScheme.outline)
        assertEquals(Color(0xFFB71C1C), FlowersLightColorScheme.error)
        assertEquals(Color(0xFFFFEBEE), FlowersLightColorScheme.errorContainer)
        assertEquals(Color(0xFF8E0000), FlowersLightColorScheme.onErrorContainer)
    }

    @Test
    fun darkColorSchemeMatchesD3Tokens() {
        assertEquals(Color(0xFF81C784), FlowersDarkColorScheme.primary)
        assertEquals(Color(0xFF102812), FlowersDarkColorScheme.onPrimary)
        assertEquals(Color(0xFF1E3A20), FlowersDarkColorScheme.primaryContainer)
        assertEquals(Color(0xFFE8F5E9), FlowersDarkColorScheme.onPrimaryContainer)
        assertEquals(Color(0xFF141714), FlowersDarkColorScheme.background)
        assertEquals(Color(0xFF1D211D), FlowersDarkColorScheme.surface)
        assertEquals(Color(0xFF262B26), FlowersDarkColorScheme.surfaceVariant)
        assertEquals(Color(0xFFE3E6E0), FlowersDarkColorScheme.onBackground)
        assertEquals(Color(0xFFB5BCB2), FlowersDarkColorScheme.onSurfaceVariant)
        assertEquals(Color(0xFF8C9389), FlowersDarkColorScheme.outline)
        assertEquals(Color(0xFFEF9A9A), FlowersDarkColorScheme.error)
        assertEquals(Color(0xFF5C1414), FlowersDarkColorScheme.errorContainer)
        assertEquals(Color(0xFFFFDAD6), FlowersDarkColorScheme.onErrorContainer)
    }

    @Test
    fun lightAndDarkSchemesMeetWcagContrastTargets() {
        listOf(FlowersLightColorScheme, FlowersDarkColorScheme).forEach { scheme ->
            assertTrue(contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5)
            assertTrue(contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5)
            assertTrue(contrastRatio(scheme.onSecondary, scheme.secondary) >= 4.5)
            assertTrue(contrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.5)
            assertTrue(contrastRatio(scheme.onBackground, scheme.background) >= 4.5)
            assertTrue(contrastRatio(scheme.onSurface, scheme.surface) >= 4.5)
            assertTrue(contrastRatio(scheme.onSurfaceVariant, scheme.surfaceVariant) >= 4.5)
            assertTrue(contrastRatio(scheme.onError, scheme.error) >= 4.5)
            assertTrue(contrastRatio(scheme.onErrorContainer, scheme.errorContainer) >= 4.5)
            assertTrue(contrastRatio(scheme.outline, scheme.surface) >= 3.0)
        }
    }

    @Test
    fun typographyMatchesD3Spec() {
        assertEquals(28.sp, Typography.headlineLarge.fontSize)
        assertEquals(34.sp, Typography.headlineLarge.lineHeight)
        assertEquals(20.sp, Typography.titleLarge.fontSize)
        assertEquals(16.sp, Typography.titleMedium.fontSize)
        assertEquals(14.sp, Typography.bodyMedium.fontSize)
        assertEquals(FontStyle.Italic, BotanicalSpeciesTextStyle.fontStyle)
        assertEquals(14.sp, BotanicalSpeciesTextStyle.fontSize)
    }
}
