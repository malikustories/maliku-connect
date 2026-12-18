package com.minicoy.connect.ui.directory

import com.minicoy.connect.ui.theme.adaptive
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import com.minicoy.connect.ui.motion.IconMotion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** Keys match the database check constraint on directory_entries.category. */
enum class DirectoryCategory(
    val key: String,
    val label: String,
    val hint: String,
    val icon: ImageVector,
    val color: Color,
    val motion: IconMotion,
) {
    Fishing("fishing", "Fishing", "Tuna catch, bait, nets", Icons.Rounded.Phishing, Color(0xFF0B7F8A), IconMotion.Sway),
    Shop("shop", "Shops", "Groceries, clothes, mobiles", Icons.Rounded.Storefront, Color(0xFFB86E12), IconMotion.Awning),
    Boat("boat", "Boats", "Lagoon trips, cargo, repairs", Icons.Rounded.DirectionsBoat, Color(0xFF2F5D8A), IconMotion.Rock),
    Health("health", "Health", "Doctors, pharmacy, hospital", Icons.Rounded.LocalHospital, Color(0xFFB5452F), IconMotion.Heartbeat),
    Government("government", "Government", "Offices, panchayat, police", Icons.Rounded.AccountBalance, Color(0xFF4B5B6B), IconMotion.Glint),
    Education("education", "Education", "Schools, tuition, classes", Icons.Rounded.School, Color(0xFF6B4FA0), IconMotion.Float),
    Food("food", "Food", "Hotels, snacks, catering", Icons.Rounded.Restaurant, Color(0xFF2E7D4F), IconMotion.Steam),
    Repair("repair", "Repairs", "Electricians, plumbers, mechanics", Icons.Rounded.Build, Color(0xFF8A5A2B), IconMotion.Wiggle),
    Other("other", "Other", "Anything else", Icons.Rounded.MoreHoriz, Color(0xFF5F6B73), IconMotion.Dots);

    companion object {
        fun of(key: String): DirectoryCategory = entries.firstOrNull { it.key == key } ?: Other
    }
}

/** A darker green than WhatsApp's brand colour so white text on it stays readable. */
val WhatsAppGreen = Color(0xFF128C4A)

/** The category colour tuned for the current theme (lifted on the Night Lagoon). */
val DirectoryCategory.tone: Color
    @Composable @ReadOnlyComposable get() = color.adaptive()
