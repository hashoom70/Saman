package ir.hashoom.saman.core

/** An inclusive range of epoch days, aligned to the Jalali calendar. */
data class Period(val start: Long, val end: Long, val title: String) {
    operator fun contains(day: Long) = day in start..end

    enum class Kind(val title: String) { DAY("روزانه"), WEEK("هفتگی"), MONTH("ماهانه"), YEAR("سالانه") }

    companion object {
        fun of(kind: Kind, day: Long): Period {
            val date = Jalali.fromEpochDay(day)
            return when (kind) {
                Kind.DAY -> Period(day, day, Jalali.format(day))
                Kind.WEEK -> (day - Jalali.weekColumn(day)).let {
                    Period(it, it + 6, "هفته " + Jalali.format(it))
                }
                Kind.MONTH -> {
                    val start = Jalali.toEpochDay(date.year, date.month, 1)
                    Period(
                        start, start + Jalali.monthLength(date.year, date.month) - 1,
                        Jalali.digits("${Jalali.monthNames[date.month - 1]} ${date.year}"),
                    )
                }
                Kind.YEAR -> Period(
                    Jalali.toEpochDay(date.year, 1, 1),
                    Jalali.toEpochDay(date.year + 1, 1, 1) - 1,
                    Jalali.digits("سال ${date.year}"),
                )
            }
        }
    }
}
