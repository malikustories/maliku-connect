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
    Lagoon("Lagoon", 0xFF0B7F8A, 0xFF4FC3C9, 0xFFE3F3F4, 0xFF0F3A40),
    Ocean("Ocean", 0xFF1F5FB0, 0xFF7FB2F0, 0xFFE3ECF8, 0xFF16314F),
    Palm("Palm", 0xFF2E7D32, 0xFF81C784, 0xFFE4F2E5, 0xFF1B3A1D),
    Coral("Coral", 0xFFC2410C, 0xFFFF9A76, 0xFFFBE9E1, 0xFF4A2014),
    Sunset("Sunset", 0xFF9A5B00, 0xFFF2B84B, 0xFFF8EEDB, 0xFF433010),
    Orchid("Orchid", 0xFF7B3FA8, 0xFFC9A0EC, 0xFFF1E7F8, 0xFF33204A),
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
