package com.minicoy.connect.data

/**
 * Minicoy's villages (avah), north to south. Sources: Lakshadweep administration (10 villages)
 * plus New Boduathiri (formed from Boduathiri in 1977). Spellings follow lakshadweep.gov.in.
 */
object Villages {
    const val OUTSIDE = "Outside Minicoy"

    val all: List<String> = listOf(
        "Kendiparty",
        "Falessery",
        "Kudehi",
        "Funhilol",
        "Aloodi",
        "Sedivalu",
        "New Boduathiri",
        "Rammedu",
        "Boduathiri",
        "Aoumagu",
        "Bada",
        OUTSIDE,
    )
}
