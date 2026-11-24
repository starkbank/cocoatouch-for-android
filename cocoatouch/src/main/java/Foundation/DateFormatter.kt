package Foundation

import java.text.DateFormat
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.TextStyle


// Writes and reads dates by Unicode (ICU) patterns, as Apple's: y yy yyyy, M MM MMM MMMM, d, E EEEE,
// a, H h K k, m, s, S (fraction), Z X x z, and 'quoted text'. Reading is strict: a field out of
// range or text left over gives nil.
class DateFormatter {

    enum class Style(val rawValue: Int) {
        none(0),
        short(1),
        medium(2),
        long(3),
        full(4)
    }

    var dateFormat: String = ""
    var locale: Locale = Locale.current
    private var zone: TimeZone = TimeZone.current
    // Swift's `TimeZone!`: assigning nil gives back the system's zone, and a read is never nil.
    var timeZone: TimeZone?
        get() {
            return zone
        }
        set(value) {
            zone = value ?: TimeZone.current
        }
    var calendar: Calendar = Calendar.current
    var dateStyle: Style = Style.none
    var timeStyle: Style = Style.none

    // The locale's own pattern for the fields of template ("dMMMM" is "d 'de' MMMM" in pt-BR and
    // "MMMM d" in en), from the CLDR data, as Apple's: set the locale first.
    fun setLocalizedDateFormatFromTemplate(dateFormatTemplate: String) {
        dateFormat = android.icu.text.DateTimePatternGenerator.getInstance(locale.javaLocale).getBestPattern(dateFormatTemplate)
    }

    fun string(from: Date): String {
        val pattern = resolvedPattern()
        val moment = zoned(from)
        val out = StringBuilder()
        for (token in tokenize(pattern)) {
            if (token.letter == null) {
                out.append(token.text)
                continue
            }
            out.append(format(token.letter, token.count, moment, from))
        }
        return out.toString()
    }

    fun date(from: String): Date? {
        val tokens = tokenize(resolvedPattern())
        val parsed = Parsed()
        var position = 0
        for ((index, token) in tokens.withIndex()) {
            if (token.letter == null) {
                if (!from.startsWith(token.text, position)) {
                    return null
                }
                position += token.text.length
                continue
            }
            val next = tokens.getOrNull(index + 1)
            val isAbutting = next?.letter != null && isNumeric(next.letter, next.count)
            position = parse(token.letter, token.count, isAbutting, from, position, parsed) ?: return null
        }
        if (position != from.length) {
            return null
        }
        return parsed.toDate(zone)
    }

    private fun resolvedPattern(): String {
        if (dateFormat.isNotEmpty() || (dateStyle == Style.none && timeStyle == Style.none)) {
            return dateFormat
        }
        val java = locale.javaLocale
        val format = when {
            timeStyle == Style.none -> DateFormat.getDateInstance(dateStyle.rawValue.toJavaStyle(), java)
            dateStyle == Style.none -> DateFormat.getTimeInstance(timeStyle.rawValue.toJavaStyle(), java)
            else -> DateFormat.getDateTimeInstance(dateStyle.rawValue.toJavaStyle(), timeStyle.rawValue.toJavaStyle(), java)
        }
        return (format as SimpleDateFormat).toPattern()
    }

    private fun Int.toJavaStyle(): Int {
        return when (this) {
            1 -> DateFormat.SHORT
            2 -> DateFormat.MEDIUM
            3 -> DateFormat.LONG
            else -> DateFormat.FULL
        }
    }

    private fun zoned(date: Date): ZonedDateTime {
        val seconds = Math.floor(date.timeIntervalSince1970).toLong()
        val nanos = Math.floor((date.timeIntervalSince1970 - seconds) * 1e9).toLong()
        return java.time.Instant.ofEpochSecond(seconds, nanos).atZone(zone.javaZone.toZoneId())
    }

    // Writing

    private fun format(letter: Char, count: Int, moment: ZonedDateTime, date: Date): String {
        val java = locale.javaLocale
        return when (letter) {
            'y', 'Y', 'u' -> if (count == 2) pad(Math.floorMod(moment.year, 100), 2) else pad(moment.year, count)
            'M', 'L' -> when {
                count <= 2 -> pad(moment.monthValue, count)
                else -> Month.of(moment.monthValue).getDisplayName(textStyle(count, letter == 'L'), java)
            }
            'd' -> pad(moment.dayOfMonth, count)
            'D' -> pad(moment.dayOfYear, count)
            'E' -> DayOfWeek.of(moment.dayOfWeek.value).getDisplayName(weekdayStyle(count), java)
            'e', 'c' -> if (count <= 2) pad(moment.dayOfWeek.value % 7 + 1, count) else DayOfWeek.of(moment.dayOfWeek.value).getDisplayName(weekdayStyle(count), java)
            'a' -> DateFormatSymbols.getInstance(java).amPmStrings[if (moment.hour < 12) 0 else 1]
            'H' -> pad(moment.hour, count)
            'h' -> pad(if (moment.hour % 12 == 0) 12 else moment.hour % 12, count)
            'K' -> pad(moment.hour % 12, count)
            'k' -> pad(if (moment.hour == 0) 24 else moment.hour, count)
            'm' -> pad(moment.minute, count)
            's' -> pad(moment.second, count)
            'S' -> fraction(moment.nano, count)
            'G' -> if (moment.year > 0) "AD" else "BC"
            'Z' -> zoneOffset(moment, count)
            'X', 'x' -> isoOffset(moment, count, letter == 'X')
            'z', 'O', 'v', 'V' -> zoneName(moment, count)
            else -> letter.toString().repeat(count)
        }
    }

    private fun pad(value: Int, width: Int): String {
        val text = Math.abs(value).toString().padStart(width, '0')
        return if (value < 0) "-$text" else text
    }

    private fun fraction(nano: Int, count: Int): String {
        val digits = nano.toString().padStart(9, '0')
        return if (count <= 9) digits.substring(0, count) else digits.padEnd(count, '0')
    }

    private fun textStyle(count: Int, isStandalone: Boolean): TextStyle {
        return when (count) {
            3 -> if (isStandalone) TextStyle.SHORT_STANDALONE else TextStyle.SHORT
            4 -> if (isStandalone) TextStyle.FULL_STANDALONE else TextStyle.FULL
            else -> if (isStandalone) TextStyle.NARROW_STANDALONE else TextStyle.NARROW
        }
    }

    private fun weekdayStyle(count: Int): TextStyle {
        return when (count) {
            4 -> TextStyle.FULL
            5 -> TextStyle.NARROW
            else -> TextStyle.SHORT
        }
    }

    // Z..ZZZ is +0000, ZZZZ is GMT+00:00, ZZZZZ is +00:00 (Z for zero).
    private fun zoneOffset(moment: ZonedDateTime, count: Int): String {
        val seconds = moment.offset.totalSeconds
        return when {
            count <= 3 -> offsetText(seconds, withColon = false, withMinutes = true)
            count == 4 -> "GMT" + (if (seconds == 0) "" else offsetText(seconds, withColon = true, withMinutes = true))
            else -> if (seconds == 0) "Z" else offsetText(seconds, withColon = true, withMinutes = true)
        }
    }

    // X: +hh or +hhmm; XX: +hhmm; XXX: +hh:mm; XXXX: +hhmm[ss]; XXXXX: +hh:mm[:ss]. Capital X writes Z for zero.
    private fun isoOffset(moment: ZonedDateTime, count: Int, isZulu: Boolean): String {
        val seconds = moment.offset.totalSeconds
        if (seconds == 0 && isZulu) {
            return "Z"
        }
        return when (count) {
            1 -> offsetText(seconds, withColon = false, withMinutes = seconds % 3600 != 0)
            2, 4 -> offsetText(seconds, withColon = false, withMinutes = true)
            else -> offsetText(seconds, withColon = true, withMinutes = true)
        }
    }

    private fun offsetText(seconds: Int, withColon: Boolean, withMinutes: Boolean): String {
        val sign = if (seconds < 0) "-" else "+"
        val total = Math.abs(seconds)
        val hours = pad(total / 3600, 2)
        if (!withMinutes) {
            return sign + hours
        }
        return sign + hours + (if (withColon) ":" else "") + pad(total % 3600 / 60, 2)
    }

    private fun zoneName(moment: ZonedDateTime, count: Int): String {
        val seconds = moment.offset.totalSeconds
        if (count >= 4) {
            return zone.javaZone.getDisplayName(zone.javaZone.inDaylightTime(java.util.Date(moment.toInstant().toEpochMilli())), java.util.TimeZone.LONG, locale.javaLocale)
        }
        if (seconds == 0) {
            return "GMT"
        }
        val total = Math.abs(seconds)
        val minutes = total % 3600 / 60
        return "GMT" + (if (seconds < 0) "-" else "+") + (total / 3600) + (if (minutes == 0) "" else ":" + pad(minutes, 2))
    }

    // Reading

    private class Parsed {
        var year: Int? = null
        var month: Int? = null
        var day: Int? = null
        var hour: Int? = null
        var minute: Int? = null
        var second: Int? = null
        var nano: Int? = null
        var isPm: Boolean? = null
        var hourStyle: Char = 'H'
        var offsetSeconds: Int? = null

        fun toDate(fallback: TimeZone): Date? {
            val year = year ?: 1970
            val month = month ?: 1
            val day = day ?: 1
            var hour = hour ?: 0
            if (hourStyle == 'h' || hourStyle == 'K') {
                hour %= 12
                if (isPm == true) {
                    hour += 12
                }
            }
            if (hourStyle == 'k') {
                hour %= 24
            }
            val minute = minute ?: 0
            val second = second ?: 0
            if (month !in 1..12 || hour !in 0..23 || minute !in 0..59 || second !in 0..59) {
                return null
            }
            if (day < 1 || day > java.time.YearMonth.of(year, month).lengthOfMonth()) {
                return null
            }
            val zone: ZoneId = offsetSeconds?.let { ZoneOffset.ofTotalSeconds(it) } ?: fallback.javaZone.toZoneId()
            val moment = LocalDateTime.of(year, month, day, hour, minute, second, nano ?: 0).atZone(zone)
            return Date(moment.toEpochSecond() + moment.nano / 1e9)
        }
    }

    private fun isNumeric(letter: Char, count: Int): Boolean {
        return when (letter) {
            'y', 'd', 'D', 'H', 'h', 'K', 'k', 'm', 's', 'S' -> true
            'M', 'L', 'e', 'c' -> count <= 2
            else -> false
        }
    }

    // Returns the position after the field, or null when the text does not fit it.
    private fun parse(letter: Char, count: Int, isAbutting: Boolean, text: String, start: Int, parsed: Parsed): Int? {
        if (isNumeric(letter, count)) {
            return parseNumber(letter, count, isAbutting, text, start, parsed)
        }
        val java = locale.javaLocale
        when (letter) {
            'M', 'L' -> {
                val names = Month.values().flatMap { month ->
                    listOf(TextStyle.FULL, TextStyle.SHORT, TextStyle.FULL_STANDALONE, TextStyle.SHORT_STANDALONE).map { month.getDisplayName(it, java) to month.value }
                }
                val found = longestName(names, text, start) ?: return null
                parsed.month = found.first
                return found.second
            }
            'E', 'e', 'c' -> {
                val names = DayOfWeek.values().flatMap { day ->
                    listOf(TextStyle.FULL, TextStyle.SHORT).map { day.getDisplayName(it, java) to day.value }
                }
                return longestName(names, text, start)?.second
            }
            'a' -> {
                val symbols = DateFormatSymbols.getInstance(java).amPmStrings
                val found = longestName(listOf(symbols[0] to 0, symbols[1] to 1), text, start) ?: return null
                parsed.isPm = found.first == 1
                return found.second
            }
            'Z', 'X', 'x', 'z', 'O' -> return parseZone(text, start, parsed)
            'G' -> {
                val found = longestName(listOf("AD" to 1, "BC" to 0), text, start) ?: return null
                return found.second
            }
        }
        return null
    }

    private fun longestName(names: List<Pair<String, Int>>, text: String, start: Int): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null
        var bestLength = 0
        for ((name, value) in names) {
            if (name.length > bestLength && text.regionMatches(start, name, 0, name.length, ignoreCase = true)) {
                best = value to start + name.length
                bestLength = name.length
            }
        }
        return best
    }

    private fun parseNumber(letter: Char, count: Int, isAbutting: Boolean, text: String, start: Int, parsed: Parsed): Int? {
        var end = start
        val limit = if (isAbutting) count else 9
        while (end < text.length && end - start < limit && text[end] in '0'..'9') {
            end += 1
        }
        if (end == start) {
            return null
        }
        val digits = text.substring(start, end)
        if (letter == 'S') {
            parsed.nano = (digits.padEnd(9, '0').substring(0, 9)).toInt()
            return end
        }
        var value = digits.toInt()
        when (letter) {
            'y' -> {
                // Two digits read "yy" as the year nearest the present, within the last 80 and next 20 years.
                if (count == 2 && digits.length == 2) {
                    val currentYear = java.time.Year.now().value
                    var candidate = currentYear - currentYear % 100 + value
                    if (candidate > currentYear + 20) {
                        candidate -= 100
                    }
                    if (candidate < currentYear - 80) {
                        candidate += 100
                    }
                    value = candidate
                }
                parsed.year = value
            }
            'M', 'L' -> parsed.month = value
            'd' -> parsed.day = value
            'H', 'h', 'K', 'k' -> {
                parsed.hour = value
                parsed.hourStyle = letter
                if (letter == 'h' && value !in 1..12 || letter == 'K' && value !in 0..11 || letter == 'H' && value !in 0..23 || letter == 'k' && value !in 1..24) {
                    return null
                }
            }
            'm' -> parsed.minute = value
            's' -> parsed.second = value
        }
        return end
    }

    // Z, +hh:mm, +hhmm, +hh, GMT, GMT+h[:mm], UTC.
    private fun parseZone(text: String, start: Int, parsed: Parsed): Int? {
        var position = start
        if (text.startsWith("Z", position)) {
            parsed.offsetSeconds = 0
            return position + 1
        }
        var isNamed = false
        if (text.startsWith("GMT", position) || text.startsWith("UTC", position)) {
            position += 3
            isNamed = true
        }
        if (position >= text.length || (text[position] != '+' && text[position] != '-')) {
            if (!isNamed) {
                return null
            }
            parsed.offsetSeconds = 0
            return position
        }
        val sign = if (text[position] == '-') -1 else 1
        position += 1
        val hourStart = position
        while (position < text.length && position - hourStart < 2 && text[position] in '0'..'9') {
            position += 1
        }
        if (position == hourStart) {
            return null
        }
        val hours = text.substring(hourStart, position).toInt()
        var minutes = 0
        var cursor = position
        if (cursor < text.length && text[cursor] == ':') {
            cursor += 1
        }
        if (cursor + 2 <= text.length && text[cursor] in '0'..'9' && text[cursor + 1] in '0'..'9') {
            minutes = text.substring(cursor, cursor + 2).toInt()
            position = cursor + 2
        }
        if (hours > 23 || minutes > 59) {
            return null
        }
        parsed.offsetSeconds = sign * (hours * 3600 + minutes * 60)
        return position
    }

    // Pattern tokens

    private class Token(val letter: Char?, val count: Int, val text: String)

    private fun tokenize(pattern: String): List<Token> {
        val tokens = ArrayList<Token>()
        var index = 0
        while (index < pattern.length) {
            val character = pattern[index]
            if (character == '\'') {
                if (index + 1 < pattern.length && pattern[index + 1] == '\'') {
                    tokens.add(Token(null, 0, "'"))
                    index += 2
                    continue
                }
                val literal = StringBuilder()
                index += 1
                while (index < pattern.length) {
                    if (pattern[index] == '\'') {
                        if (index + 1 < pattern.length && pattern[index + 1] == '\'') {
                            literal.append('\'')
                            index += 2
                            continue
                        }
                        break
                    }
                    literal.append(pattern[index])
                    index += 1
                }
                index += 1
                tokens.add(Token(null, 0, literal.toString()))
                continue
            }
            if (!character.isLetter() || character.code >= 128) {
                tokens.add(Token(null, 0, character.toString()))
                index += 1
                continue
            }
            var end = index
            while (end < pattern.length && pattern[end] == character) {
                end += 1
            }
            tokens.add(Token(character, end - index, ""))
            index = end
        }
        return tokens
    }
}
