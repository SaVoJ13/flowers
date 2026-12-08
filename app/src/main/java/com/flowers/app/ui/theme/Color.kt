package com.flowers.app.ui.theme

import androidx.compose.ui.graphics.Color

// D3 Design System — Light Theme tokens (derived from S02, S01, S06)
val PrimaryLight = Color(0xFF2E7D32)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFE8F3E8)
val OnPrimaryContainerLight = Color(0xFF1B5E20)

val SecondaryLight = Color(0xFF4E6B50)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFD8E7D6)
val OnSecondaryContainerLight = Color(0xFF162A18)

val BackgroundLight = Color(0xFFFBFDF7)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEEF3EC)
val TextPrimaryLight = Color(0xFF191C19)
val TextSecondaryLight = Color(0xFF424940)
val OutlineLight = Color(0xFF727970)
val OutlineVariantLight = Color(0xFFC3CDC0)

val ErrorLight = Color(0xFFB71C1C)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFEBEE)
val OnErrorContainerLight = Color(0xFF8E0000)
val WarningLight = Color(0xFF9E5200)

// D3 Design System — Dark Theme tokens
val PrimaryDark = Color(0xFF81C784)
val OnPrimaryDark = Color(0xFF102812)
val PrimaryContainerDark = Color(0xFF1E3A20)
val OnPrimaryContainerDark = Color(0xFFE8F5E9)

val SecondaryDark = Color(0xFFA5D6A7)
val OnSecondaryDark = Color(0xFF122C15)
val SecondaryContainerDark = Color(0xFF2B432D)
val OnSecondaryContainerDark = Color(0xFFD8E7D6)

val BackgroundDark = Color(0xFF141714)
val SurfaceDark = Color(0xFF1D211D)
val SurfaceVariantDark = Color(0xFF262B26)
val TextPrimaryDark = Color(0xFFE3E6E0)
val TextSecondaryDark = Color(0xFFB5BCB2)
val OutlineDark = Color(0xFF8C9389)
val OutlineVariantDark = Color(0xFF444C43)

val ErrorDark = Color(0xFFEF9A9A)
val OnErrorDark = Color(0xFF410002)
val ErrorContainerDark = Color(0xFF5C1414)
val OnErrorContainerDark = Color(0xFFFFDAD6)

// Hero header scrim and shared warning accent
val HeroScrimForest = Color(0xFF1B4D20)
val AccentAmber = Color(0xFFFFA000)

// Calm Coach Design System tokens
object CalmCoachColors {
    // Light palette
    val WarmIvoryBackground = Color(0xFFFBF7F1)
    val WarmCardSurface = Color(0xFFFFFDF9)
    val WarmSurfaceMuted = Color(0xFFF2ECE1)
    val DeepForestGreen = Color(0xFF274A25)
    val OnDeepForest = Color(0xFFFFFFFF)
    val MutedSage = Color(0xFFE4E9D6)
    val MutedSageText = Color(0xFF435542)
    val RestrainedTerracotta = Color(0xFFC67B52)
    val CautionAmber = Color(0xFFD9822B)
    val CautionAmberContainer = Color(0xFFFFF3E0)
    val ErrorRed = Color(0xFFB71C1C)
    val TextPrimary = Color(0xFF1C211B)
    val TextSecondary = Color(0xFF525A50)
    val SoftDivider = Color(0xFFE6DFD3)

    // Dark palette equivalents
    val DarkBackground = Color(0xFF141714)
    val DarkCardSurface = Color(0xFF1D221D)
    val DarkSurfaceMuted = Color(0xFF262C26)
    val DarkDeepForest = Color(0xFF81C784)
    val DarkMutedSage = Color(0xFF2B3A2C)
    val DarkMutedSageText = Color(0xFFC5DBC3)
    val DarkCautionAmber = Color(0xFFFFB74D)
    val DarkCautionAmberContainer = Color(0xFF3E2A14)
    val DarkTextPrimary = Color(0xFFE5E8E2)
    val DarkTextSecondary = Color(0xFFB3BCB1)
}

// Legacy aliases preserved for existing callers
val ForestGreen = PrimaryLight
val ForestGreenLight = PrimaryDark
val LeafSecondary = SecondaryLight
val LeafSecondaryLight = SecondaryDark
val TerracottaError = ErrorLight
