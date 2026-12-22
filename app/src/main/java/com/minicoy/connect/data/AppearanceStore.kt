package com.minicoy.connect.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Light, dark, or follow the phone. Stays on this phone only. */
/**
 * Island accent colours. Each has a deeper shade for the light theme (white text on it passes
 * WCAG AA) and a brighter one for the Night Lagoon (dark text on it passes AA).
 */
enum class AccentColor(val label: String, val light: Long, val dark: Long, val lightTint: Long, val darkTint: Long) {
    Lagoon("Lagoon", 0xFF007A87, 0xFF5CE9E4, 0xFFD1F2F0, 0xFF0B4350),
    Ocean("Ocean", 0xFF1B62B8, 0xFF86BBFF, 0xFFDCEAFC, 0xFF143659),
    Palm("Palm", 0xFF22803F, 0xFF7FDC94, 0xFFDBF3E1, 0xFF143F22),
    Coral("Coral", 0xFFC8431F, 0xFFFF9C7A, 0xFFFDE4DA, 0xFF4D2114),
    Sunset("Sunset", 0xFFA35A00, 0xFFFFC45C, 0xFFFBEBD0, 0xFF4A3210),
    Orchid("Orchid", 0xFF8A3FB0, 0xFFD9A8F7, 0xFFF4E4FB, 0xFF3B2050),
}

enum class Appearance(val label: String) { System("Same as phone"), Light("Light"), Dark("Dark") }

class AppearanceStore(context: Context) {
    private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(
        runCatching { Appearance.valueOf(prefs.getString("mode", null) ?: "System") }.getOrDefault(Appearance.System)
    )
    val mode: StateFlow<Appearance> = _mode.asStateFlow()

    fun set(mode: Appearance) {
        prefs.edit().putString("mode", mode.name).apply()
        _mode.value = mode
    }

    private val _accent = MutableStateFlow(
        runCatching { AccentColor.valueOf(prefs.getString("accent", null) ?: "Lagoon") }.getOrDefault(AccentColor.Lagoon)
    )
    /** The app's highlight colour (buttons, links, selected tabs). */
    val accent: StateFlow<AccentColor> = _accent.asStateFlow()

    private val _villageColours = MutableStateFlow(prefs.getBoolean("village_colours", true))
    /** Use my village's colours and emblem instead of the app colour (on by default). */
    val villageColours: StateFlow<Boolean> = _villageColours.asStateFlow()

    fun setVillageColours(on: Boolean) {
        prefs.edit().putBoolean("village_colours", on).apply()
        _villageColours.value = on
    }

    fun setAccent(accent: AccentColor) {
        prefs.edit().putString("accent", accent.name).apply()
        _accent.value = accent
    }
}
