package Foundation


// An instant, in seconds since 1970 (Swift counts from 2001; `timeIntervalSinceReferenceDate` converts).
data class Date(val timeIntervalSince1970: TimeInterval = System.currentTimeMillis() / 1000.0) : Comparable<Date> {

    companion object {

        private const val referenceOffset = 978307200.0

        operator fun invoke(timeIntervalSinceNow: TimeInterval): Date {
            return Date(System.currentTimeMillis() / 1000.0 + timeIntervalSinceNow)
        }

        // The Unit keeps this apart from `invoke(timeIntervalSinceNow)`: Kotlin tells overloads by types, not names.
        operator fun invoke(timeIntervalSinceReferenceDate: TimeInterval, unused: Unit = Unit): Date {
            return Date(timeIntervalSinceReferenceDate + referenceOffset)
        }
    }

    val timeIntervalSinceReferenceDate: TimeInterval
        get() {
            return timeIntervalSince1970 - referenceOffset
        }

    val timeIntervalSinceNow: TimeInterval
        get() {
            return timeIntervalSince1970 - System.currentTimeMillis() / 1000.0
        }

    fun addingTimeInterval(timeInterval: TimeInterval): Date {
        return Date(timeIntervalSince1970 + timeInterval)
    }

    fun timeIntervalSince(date: Date): TimeInterval {
        return timeIntervalSince1970 - date.timeIntervalSince1970
    }

    operator fun plus(timeInterval: TimeInterval): Date {
        return addingTimeInterval(timeInterval)
    }

    operator fun minus(timeInterval: TimeInterval): Date {
        return addingTimeInterval(-timeInterval)
    }

    override fun compareTo(other: Date): Int {
        return timeIntervalSince1970.compareTo(other.timeIntervalSince1970)
    }
}
