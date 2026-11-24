package Foundation

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit


// Gregorian arithmetic on java.time. `islamicUmmAlQura` is accepted and computes as Gregorian.
class Calendar(val identifier: Identifier, var timeZone: TimeZone = TimeZone.current, var locale: Locale? = null) {

    enum class Identifier {
        gregorian,
        islamicUmmAlQura
    }

    enum class Component {
        era,
        year,
        month,
        day,
        hour,
        minute,
        second,
        weekday,
        nanosecond
    }

    companion object {

        val current: Calendar
            get() {
                return Calendar(Identifier.gregorian, TimeZone.current, Locale.current)
            }
    }

    private val zone: ZoneId
        get() {
            return timeZone.javaZone.toZoneId()
        }

    private val javaLocale: java.util.Locale
        get() {
            return (locale ?: Locale.current).javaLocale
        }

    // Sunday first, like Swift.
    val shortWeekdaySymbols: List<String>
        get() {
            val days = listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
            return days.map { it.getDisplayName(TextStyle.SHORT, javaLocale) }
        }

    fun startOfDay(`for`: Date): Date {
        val day = zoned(`for`).toLocalDate()
        return instant(day.atStartOfDay(zone))
    }

    fun date(byAdding: Component, value: Int, to: Date): Date? {
        val moment = zoned(to)
        val result = when (byAdding) {
            Component.year -> moment.plusYears(value.toLong())
            Component.month -> moment.plusMonths(value.toLong())
            Component.day -> moment.plusDays(value.toLong())
            Component.hour -> moment.plusHours(value.toLong())
            Component.minute -> moment.plusMinutes(value.toLong())
            Component.second -> moment.plusSeconds(value.toLong())
            Component.nanosecond -> moment.plusNanos(value.toLong())
            else -> return null
        }
        return instant(result)
    }

    // Missing fields are the first value of their unit (year 1970 when the year is missing, as the epoch).
    fun date(from: DateComponents): Date? {
        val year = from.year ?: 1970
        val month = from.month ?: 1
        val day = from.day ?: 1
        if (month !in 1..12 || day !in 1..31) {
            return null
        }
        return try {
            val base = LocalDateTime.of(year, 1, 1, 0, 0).plusMonths((month - 1).toLong()).plusDays((day - 1).toLong())
                .plusHours((from.hour ?: 0).toLong()).plusMinutes((from.minute ?: 0).toLong())
                .plusSeconds((from.second ?: 0).toLong()).plusNanos((from.nanosecond ?: 0).toLong())
            instant(base.atZone((from.timeZone ?: timeZone).javaZone.toZoneId()))
        } catch (error: java.time.DateTimeException) {
            null
        }
    }

    // Only the components asked for, as Apple's: the calendar and the time zone are not among them,
    // so another calendar's date(from:) reads the fields in its own zone.
    fun dateComponents(components: Set<Component>, from: Date): DateComponents {
        val moment = zoned(from)
        val result = DateComponents()
        for (component in components) {
            when (component) {
                Component.era -> result.era = if (moment.year > 0) 1 else 0
                Component.year -> result.year = moment.year
                Component.month -> result.month = moment.monthValue
                Component.day -> result.day = moment.dayOfMonth
                Component.hour -> result.hour = moment.hour
                Component.minute -> result.minute = moment.minute
                Component.second -> result.second = moment.second
                Component.nanosecond -> result.nanosecond = moment.nano
                Component.weekday -> result.weekday = moment.dayOfWeek.value % 7 + 1
            }
        }
        return result
    }

    // How many whole units lie between the two dates.
    fun dateComponents(components: Set<Component>, from: Date, to: Date): DateComponents {
        val start = zoned(from)
        val end = zoned(to)
        val result = DateComponents()
        var cursor = start
        val order = listOf(Component.year, Component.month, Component.day, Component.hour, Component.minute, Component.second)
        // Only the units asked for take their share: [.day] over a year and a day is 366 days.
        for (component in order) {
            if (!components.contains(component)) {
                continue
            }
            val unit = unitOf(component)
            val amount = unit.between(cursor, end)
            cursor = cursor.plus(amount, unit)
            when (component) {
                Component.year -> result.year = amount.toInt()
                Component.month -> result.month = amount.toInt()
                Component.day -> result.day = amount.toInt()
                Component.hour -> result.hour = amount.toInt()
                Component.minute -> result.minute = amount.toInt()
                Component.second -> result.second = amount.toInt()
                else -> Unit
            }
        }
        return result
    }

    fun component(component: Component, from: Date): Int {
        return when (component) {
            Component.era -> dateComponents(setOf(component), from).era!!
            Component.year -> zoned(from).year
            Component.month -> zoned(from).monthValue
            Component.day -> zoned(from).dayOfMonth
            Component.hour -> zoned(from).hour
            Component.minute -> zoned(from).minute
            Component.second -> zoned(from).second
            Component.nanosecond -> zoned(from).nano
            Component.weekday -> zoned(from).dayOfWeek.value % 7 + 1
        }
    }

    fun compare(first: Date, to: Date, toGranularity: Component): ComparisonResult {
        val unit = unitOf(toGranularity)
        val left = zoned(first).truncatedTo(truncation(unit))
        val right = zoned(to).truncatedTo(truncation(unit))
        return ComparisonResult(truncate(left, unit).compareTo(truncate(right, unit)))
    }

    private fun zoned(date: Date): ZonedDateTime {
        val seconds = Math.floor(date.timeIntervalSince1970).toLong()
        val nanos = Math.round((date.timeIntervalSince1970 - seconds) * 1e9)
        return java.time.Instant.ofEpochSecond(seconds, nanos).atZone(zone)
    }

    private fun instant(moment: ZonedDateTime): Date {
        return Date(moment.toEpochSecond() + moment.nano / 1e9)
    }

    private fun unitOf(component: Component): ChronoUnit {
        return when (component) {
            Component.era -> ChronoUnit.ERAS
            Component.year -> ChronoUnit.YEARS
            Component.month -> ChronoUnit.MONTHS
            Component.day, Component.weekday -> ChronoUnit.DAYS
            Component.hour -> ChronoUnit.HOURS
            Component.minute -> ChronoUnit.MINUTES
            Component.second -> ChronoUnit.SECONDS
            Component.nanosecond -> ChronoUnit.NANOS
        }
    }

    // ZonedDateTime cannot truncate to months or years: the day is the coarsest it keeps.
    private fun truncation(unit: ChronoUnit): ChronoUnit {
        return if (unit == ChronoUnit.YEARS || unit == ChronoUnit.MONTHS || unit == ChronoUnit.ERAS) ChronoUnit.DAYS else unit
    }

    private fun truncate(moment: ZonedDateTime, unit: ChronoUnit): ZonedDateTime {
        return when (unit) {
            ChronoUnit.YEARS -> moment.withDayOfYear(1)
            ChronoUnit.MONTHS -> moment.withDayOfMonth(1)
            else -> moment
        }
    }
}
