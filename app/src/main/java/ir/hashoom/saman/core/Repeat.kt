package ir.hashoom.saman.core

/** Stored by name in the database. Monthly and yearly steps follow the Jalali calendar. */
enum class Repeat(val title: String) {
    NONE("بدون تکرار"), DAILY("هر روز"), WEEKLY("هر هفته"), MONTHLY("هر ماه"), YEARLY("هر سال");

    /**
     * The next due day after [day]. [anchor] is the day of month the series started on, so that
     * a task due on the 31st returns to the 31st after a shorter month.
     */
    fun next(day: Long, anchor: Int = Jalali.fromEpochDay(day).day): Long {
        val date = Jalali.fromEpochDay(day)
        fun at(year: Int, month: Int) =
            Jalali.toEpochDay(year, month, minOf(anchor, Jalali.monthLength(year, month)))
        return when (this) {
            NONE -> day
            DAILY -> day + 1
            WEEKLY -> day + 7
            MONTHLY -> if (date.month == 12) at(date.year + 1, 1) else at(date.year, date.month + 1)
            YEARLY -> at(date.year + 1, date.month)
        }
    }
}
