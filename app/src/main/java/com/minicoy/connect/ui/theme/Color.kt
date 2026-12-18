package com.minicoy.connect.ui.theme

import androidx.compose.ui.graphics.Color

// 60% base: soft island cream, with three surface steps above it
val Sand = Color(0xFFFAF7F1)
val SurfaceWhite = Color(0xFFFFFFFF)
val SandLow = Color(0xFFF6F1E8)
val SandDeep = Color(0xFFF0EADF)
val SandDeepest = Color(0xFFE8E1D3)

// 30% complement
val OceanNavy = Color(0xFF0B2A3C)

// 10% accent. Lagoon is darkened so white text on it passes WCAG AA.
val Lagoon = Color(0xFF0B7F8A)
val LagoonLight = Color(0xFF0E9AA7)
val LagoonTint = Color(0xFFE3F3F4)

// Reserved for likes and alerts only
val Coral = Color(0xFFF26B5B)
val CoralDeep = Color(0xFFC6432F)

// Text opacity steps on the navy
val TextPrimary = OceanNavy
val TextBody = OceanNavy.copy(alpha = 0.80f)
val TextSecondary = OceanNavy.copy(alpha = 0.64f)

// Night lagoon: the dark theme. Deep ocean base, moonlit text, a brighter lagoon so it glows.
val NightOcean = Color(0xFF0A1620)
val NightSurface = Color(0xFF12222E)
val NightSurfaceHigh = Color(0xFF1A2D3B)
val Moonlight = Color(0xFFE6EEF0)
val LagoonGlow = Color(0xFF4FC3C9)
val LagoonNight = Color(0xFF0F3A40)
val CoralNight = Color(0xFFFF8A7A)
