package fi.clocklings.domain

/**
 * Colloquial Finnish clock readings. Time is measured in minutes from midnight or noon.
 */
object FinnishTime : TimeLanguage {
    private val NUM =
        listOf(
            "",
            "yksi",
            "kaksi",
            "kolme",
            "neljä",
            "viisi",
            "kuusi",
            "seitsemän",
            "kahdeksan",
            "yhdeksän",
            "kymmenen",
            "yksitoista",
            "kaksitoista",
            "kolmetoista",
            "neljätoista",
            "viisitoista",
            "kuusitoista",
            "seitsemäntoista",
            "kahdeksantoista",
            "yhdeksäntoista",
            "kaksikymmentä",
        )
    private val PART = mapOf(5 to "viittä", 10 to "kymmentä", 15 to "varttia", 20 to "kahtakymmentä")
    private val TENS = listOf("", "", "kaksikymmentä", "kolmekymmentä", "neljäkymmentä", "viisikymmentä")

    private fun minutesPhrase(n: Int): String = PART[n] ?: if (n == 1) "yksi minuutti" else "${NUM[n]} minuuttia"

    /** Kellonaika sanoina 12 tunnin kellossa, esim. "viittä vaille puoli neljä". */
    override fun timeWords(total: Int): String {
        val time = ClockTime.reading(total, false)
        val m = time.minute
        val hour = NUM[time.hour]
        val next = NUM[time.nextHour]
        return when {
            m == 0 -> "tasan $hour"

            m == ClockTime.MINUTES_PER_HALF_HOUR -> "puoli $next"

            m <= HOUR_RELATIVE_LIMIT -> "${minutesPhrase(m)} yli $hour"

            m < ClockTime.MINUTES_PER_HALF_HOUR -> "${minutesPhrase(
                ClockTime.MINUTES_PER_HALF_HOUR - m,
            )} vaille puoli $next"

            m < NEXT_HOUR_FROM -> "${minutesPhrase(m - ClockTime.MINUTES_PER_HALF_HOUR)} yli puoli $next"

            else -> "${minutesPhrase(ClockTime.MINUTES_PER_HOUR - m)} vaille $next"
        }
    }

    /** Numeroaika: "3.30" tai 24 h -tilassa "15.30". */
    override fun digital(
        total: Int,
        h24: Boolean,
    ): String = ClockTime.reading(total, h24).formatDigital('.', padHour = false)

    override fun dayPart(total: Int): DayPart {
        val time = ClockTime.reading(total, true)
        return when {
            time.isMidnight -> DayPart("keskiyö", "keskiyöllä", time.isSun)
            time.isNoon -> DayPart("keskipäivä", "keskipäivällä", time.isSun)
            time.hour < MORNING_FROM || time.hour >= NIGHT_FROM -> DayPart("yö", "yöllä", time.isSun)
            time.hour < LATE_MORNING_FROM -> DayPart("aamu", "aamulla", time.isSun)
            time.hour < ClockTime.HOURS_PER_HALF_DAY -> DayPart("aamupäivä", "aamupäivällä", time.isSun)
            time.hour < EVENING_FROM -> DayPart("iltapäivä", "iltapäivällä", time.isSun)
            else -> DayPart("ilta", "illalla", time.isSun)
        }
    }

    private fun numWord(n: Int): String =
        when {
            n == 0 -> "nolla"
            n <= LAST_SIMPLE_NUMBER -> NUM[n]
            else -> TENS[n / DECIMAL_BASE] + (if (n % DECIMAL_BASE != 0) NUM[n % DECIMAL_BASE] else "")
        }

    override fun numericWords(
        total: Int,
        h24: Boolean,
    ): String {
        val time = ClockTime.reading(total, h24)
        if (!h24 && time.minute == 0) return timeWords(total)
        val minutes = if (time.minute < DECIMAL_BASE) "nolla ${numWord(time.minute)}" else numWord(time.minute)
        return "${numWord(time.hour)} $minutes"
    }
}

fun String.capitalizeFirst(): String = replaceFirstChar { it.uppercaseChar() }

private const val HOUR_RELATIVE_LIMIT = 20
private const val NEXT_HOUR_FROM = 40
private const val MORNING_FROM = 5
private const val NIGHT_FROM = 22
private const val LATE_MORNING_FROM = 10
private const val EVENING_FROM = 18
private const val LAST_SIMPLE_NUMBER = 20
private const val DECIMAL_BASE = 10
