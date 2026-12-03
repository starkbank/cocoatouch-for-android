package Foundation


data class DateComponents(
    var calendar: Calendar? = null,
    var timeZone: TimeZone? = null,
    var era: Int? = null,
    var year: Int? = null,
    var month: Int? = null,
    var day: Int? = null,
    var hour: Int? = null,
    var minute: Int? = null,
    var second: Int? = null,
    var nanosecond: Int? = null,
    var weekday: Int? = null
)
