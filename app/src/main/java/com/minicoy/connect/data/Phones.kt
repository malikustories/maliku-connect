package com.minicoy.connect.data

/** Phone helpers for Indian numbers (mobiles are 10 digits, +91 country code). */
object Phones {
    /** Keeps digits and a leading +. */
    fun clean(raw: String): String {
        val t = raw.trim()
        val digits = t.filter { it.isDigit() }
        return if (t.startsWith("+")) "+$digits" else digits
    }

    fun digitCount(raw: String) = raw.count { it.isDigit() }

    fun isValid(raw: String) = digitCount(raw) in 6..15

    fun dialUri(raw: String) = "tel:" + clean(raw)

    /** wa.me needs the full international number without + or leading zeros. */
    fun whatsappUrl(raw: String): String {
        var d = raw.filter { it.isDigit() }.trimStart('0')
        if (d.length == 10) d = "91$d"
        return "https://wa.me/$d"
    }

    /** "9876543210" → "98765 43210", "+919876543210" → "+91 98765 43210". */
    fun pretty(raw: String): String {
        val c = clean(raw)
        val d = c.filter { it.isDigit() }
        return when {
            d.length == 10 && !c.startsWith("+") -> "${d.take(5)} ${d.drop(5)}"
            c.startsWith("+91") && d.length == 12 -> "+91 ${d.drop(2).take(5)} ${d.drop(7)}"
            else -> c
        }
    }
}
