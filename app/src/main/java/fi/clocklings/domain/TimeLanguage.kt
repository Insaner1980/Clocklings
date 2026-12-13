package fi.clocklings.domain

enum class Greeting { MORNING, DAY, EVENING, NIGHT }

/** A contextual day label, its phrase form and the teaching sun indicator. */
data class DayPart(
    val name: String,
    val adverb: String,
    val isSun: Boolean,
)

internal fun ClockReading.formatDigital(
    separator: Char,
    padHour: Boolean,
): String {
    val displayHour = if (padHour) hour.toString().padStart(2, '0') else hour.toString()
    return "$displayHour$separator${minute.toString().padStart(2, '0')}"
}

interface TimeLanguage {
    /** An analog reading with no inferred morning, evening, noon or midnight. */
    fun timeWords(total: Int): String

    fun digital(
        total: Int,
        h24: Boolean = false,
    ): String = ClockTime.reading(total, h24).formatDigital(':', padHour = h24)

    fun numericWords(
        total: Int,
        h24: Boolean = false,
    ): String

    fun dayPart(total: Int): DayPart

    /** Contextual period for the phrase. Languages that qualify the named hour override the actual-time default. */
    fun referencedDayPart(total: Int): DayPart = dayPart(total)

    fun fullWords(
        total: Int,
        h24: Boolean,
    ): String {
        if (!h24) return timeWords(total)
        val time = ClockTime.mod(total, ClockTime.DAY)
        return if (time == 0 || time == ClockTime.HALF_DAY) {
            dayPart(time).name
        } else {
            "${timeWords(time)} ${referencedDayPart(time).adverb}"
        }
    }

    fun greeting(total: Int): Greeting = EnglishTime.greeting(total)
}

fun timeLanguage(language: AppLanguage): TimeLanguage =
    when (language) {
        AppLanguage.ENGLISH -> EnglishTime
        AppLanguage.FINNISH -> FinnishTime
        AppLanguage.SWEDISH -> SwedishTime
        AppLanguage.GERMAN -> GermanTime
        AppLanguage.FRENCH -> FrenchTime
        AppLanguage.SPANISH -> SpanishTime
        AppLanguage.PORTUGUESE_BRAZIL -> BrazilianPortugueseTime
    }
