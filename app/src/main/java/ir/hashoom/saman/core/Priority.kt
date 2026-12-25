package ir.hashoom.saman.core

/** Stored by name in the database: never rename an entry without a migration. */
enum class Priority(val title: String, val color: Long) {
    IMPORTANT_URGENT("مهم و فوری", 0xFFD13438),
    IMPORTANT_NOT_URGENT("مهم و غیرفوری", 0xFF2564CF),
    NOT_IMPORTANT_URGENT("غیرمهم و فوری", 0xFFCA5010),
    NOT_IMPORTANT_NOT_URGENT("غیرمهم و غیرفوری", 0xFF498205),
    UNPRIORITIZED("اولویت‌بندی نشده", 0xFF69797E),
}
