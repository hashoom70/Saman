package ir.hashoom.saman.core

/** Jalali (Solar Hijri) calendar over ISO epoch days. Arithmetic (Birashk/jalaali) algorithm. */
data class JalaliDate(val year: Int, val month: Int, val day: Int) {
    fun toEpochDay(): Long = Jalali.toEpochDay(year, month, day)
}

object Jalali {
    val monthNames = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
    )

    private val breaks = intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210,
        1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
    )

    /** Returns (years since last leap year, day of March on which Farvardin 1 falls). */
    private fun yearInfo(jy: Int): Pair<Int, Int> {
        require(jy >= breaks.first() && jy < breaks.last()) { "Unsupported year $jy" }
        val gy = jy + 621
        var leapJ = -14
        var jp = breaks[0]
        var jump = 0
        for (i in 1 until breaks.size) {
            val jm = breaks[i]
            jump = jm - jp
            if (jy < jm) break
            leapJ += jump / 33 * 8 + (jump % 33) / 4
            jp = jm
        }
        var n = jy - jp
        leapJ += n / 33 * 8 + (n % 33 + 3) / 4
        if (jump % 33 == 4 && jump - n == 4) leapJ += 1
        val leapG = gy / 4 - (gy / 100 + 1) * 3 / 4 - 150
        val march = 20 + leapJ - leapG
        if (jump - n < 6) n = n - jump + (jump + 4) / 33 * 33
        var leap = ((n + 1) % 33 - 1) % 4
        if (leap == -1) leap = 4
        return leap to march
    }

    fun isLeap(year: Int): Boolean = yearInfo(year).first == 0

    fun monthLength(year: Int, month: Int): Int = when {
        month <= 6 -> 31
        month <= 11 -> 30
        else -> if (isLeap(year)) 30 else 29
    }

    private fun firstDay(year: Int): Long =
        java.time.LocalDate.of(year + 621, 3, yearInfo(year).second).toEpochDay()

    fun toEpochDay(year: Int, month: Int, day: Int): Long {
        require(month in 1..12 && day in 1..monthLength(year, month)) { "Invalid date $year/$month/$day" }
        val before = if (month <= 7) (month - 1) * 31 else (month - 1) * 30 + 6
        return firstDay(year) + before + day - 1
    }

    fun fromEpochDay(epochDay: Long): JalaliDate {
        var year = java.time.LocalDate.ofEpochDay(epochDay).year - 621
        if (epochDay < firstDay(year)) year -= 1
        val offset = (epochDay - firstDay(year)).toInt()
        return if (offset < 186) JalaliDate(year, offset / 31 + 1, offset % 31 + 1)
        else JalaliDate(year, (offset - 186) / 30 + 7, (offset - 186) % 30 + 1)
    }

    /** Column in a Saturday-first week (0 = Saturday). */
    fun weekColumn(epochDay: Long): Int = Math.floorMod(epochDay + 5, 7L).toInt()

    fun digits(text: String): String =
        text.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

    fun format(epochDay: Long): String {
        val d = fromEpochDay(epochDay)
        return digits("${d.day} ${monthNames[d.month - 1]} ${d.year}")
    }
}
