package Foundation


// "2026-11-14T15:00:00Z": the internet date-time form, to the second, in GMT.
class ISO8601DateFormatter {

    private val formatter = DateFormatter().also {
        it.locale = Locale("en_US_POSIX")
        it.timeZone = TimeZone(secondsFromGMT = 0)!!
        it.dateFormat = "yyyy-MM-dd'T'HH:mm:ssXXX"
    }

    var timeZone: TimeZone
        get() {
            return formatter.timeZone!!
        }
        set(value) {
            formatter.timeZone = value
        }

    fun date(from: String): Date? {
        return formatter.date(from = from)
    }

    fun string(from: Date): String {
        return formatter.string(from = from)
    }
}
