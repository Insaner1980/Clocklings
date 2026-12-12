package fi.clocklings.domain

/** The shared English past/to style selected for Clocklings. */
object EnglishTime : TimeLanguage {
    private val small =
        listOf(
            "zero",
            "one",
            "two",
            "three",
            "four",
            "five",
            "six",
            "seven",
            "eight",
            "nine",
            "ten",
            "eleven",
            "twelve",
            "thirteen",
            "fourteen",
            "fifteen",
            "sixteen",
            "seventeen",
            "eighteen",
            "nineteen",
        )
    private val tens = listOf("", "", "twenty", "thirty", "forty", "fifty")

    private fun number(value: Int): String =
        if (value < small.size) {
            small[value]
        } else {
            tens[value / DECIMAL_BASE] + if (value % DECIMAL_BASE == 0) "" else "-${small[value % DECIMAL_BASE]}"
        }

    override fun timeWords(total: Int): String {
        val time = ClockTime.reading(total, false)
        val minute = time.minute
        return when {
            minute == 0 -> "${number(time.hour)} o'clock"
            minute == MINUTES_PER_QUARTER_HOUR -> "quarter past ${number(time.hour)}"
            minute == ClockTime.MINUTES_PER_HALF_HOUR -> "half past ${number(time.hour)}"
            minute == ClockTime.MINUTES_PER_HOUR - MINUTES_PER_QUARTER_HOUR -> "quarter to ${number(time.nextHour)}"
            minute < ClockTime.MINUTES_PER_HALF_HOUR -> "${minutePhrase(minute)} past ${number(time.hour)}"
            else -> "${minutePhrase(ClockTime.MINUTES_PER_HOUR - minute)} to ${number(time.nextHour)}"
        }
    }

    private fun minutePhrase(minute: Int): String =
        when {
            minute == 1 -> "one minute"
            minute % ClockTime.MINUTES_PER_NUMBER == 0 -> number(minute)
            else -> "${number(minute)} minutes"
        }

    override fun numericWords(
        total: Int,
        h24: Boolean,
    ): String {
        val time = ClockTime.reading(total, h24)
        if (!h24 && time.minute == 0) return timeWords(total)
        val minutes =
            when {
                time.minute == 0 -> "zero zero"
                time.minute < DECIMAL_BASE -> "oh ${number(time.minute)}"
                else -> number(time.minute)
            }
        return "${number(time.hour)} $minutes"
    }

    override fun dayPart(total: Int): DayPart {
        val time = ClockTime.reading(total, true)
        return when {
            time.isMidnight -> DayPart("midnight", "at midnight", time.isSun)
            time.isNoon -> DayPart("noon", "at noon", time.isSun)
            time.hour < MORNING_FROM || time.hour >= NIGHT_FROM -> DayPart("night", "at night", time.isSun)
            time.hour < ClockTime.HOURS_PER_HALF_DAY -> DayPart("morning", "in the morning", time.isSun)
            time.hour < EVENING_FROM -> DayPart("afternoon", "in the afternoon", time.isSun)
            else -> DayPart("evening", "in the evening", time.isSun)
        }
    }

    override fun greeting(total: Int): Greeting =
        when (ClockTime.reading(total, true).hour) {
            in MORNING_FROM until DAY_GREETING_FROM -> Greeting.MORNING
            in DAY_GREETING_FROM until EVENING_FROM -> Greeting.DAY
            in EVENING_FROM until NIGHT_FROM -> Greeting.EVENING
            else -> Greeting.NIGHT
        }
}

private const val DECIMAL_BASE = 10
private const val MINUTES_PER_QUARTER_HOUR = 15
private const val MORNING_FROM = 5
private const val DAY_GREETING_FROM = 10
private const val EVENING_FROM = 18
private const val NIGHT_FROM = 22
