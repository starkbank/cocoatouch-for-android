package Foundation


// Swift's traps: a failed precondition stops the program, here with an exception.
fun precondition(condition: Boolean, message: String = "") {
    if (!condition) {
        throw IllegalStateException("Precondition failed: $message")
    }
}

fun preconditionFailure(message: String = ""): Nothing {
    throw IllegalStateException("Fatal error: $message")
}

fun fatalError(message: String = ""): Nothing {
    throw IllegalStateException("Fatal error: $message")
}

typealias CFTimeInterval = Double

// Swift's metatype `T.Type` (`type: Answer.Type`, called with `Answer.self`) is `KClass<Answer>` (called
// with `Answer::class`); the name lets an app file write the parameter without a kotlin.reflect import.
typealias KClass<T> = kotlin.reflect.KClass<T & Any>

// Seconds on a monotonic clock, as CoreAnimation's media time: the animation clock's (MonotonicClock).
fun CACurrentMediaTime(): CFTimeInterval {
    return Foundation.android.MonotonicClock.seconds()
}

val Float.Companion.infinity: Float
    get() {
        return POSITIVE_INFINITY
    }

// `Int.random(in: 0..<10)` is `Int.random(`in` = 0 until 10)`; `CFTimeInterval.random(in: 0.0...x)` is `Double.random(`in` = 0.0..x)`.
fun Int.Companion.random(`in`: IntRange): Int {
    return `in`.random()
}

fun Double.Companion.random(`in`: ClosedFloatingPointRange<Double>): Double {
    return `in`.start + Math.random() * (`in`.endInclusive - `in`.start)
}

fun <T> MutableSet<T>.subtract(other: Iterable<T>) {
    removeAll(other.toSet())
}


// `type(of: value)` is `type(of = value)`: the runtime class, comparable with `Page::class`.
// `#available(iOS 16, *)` is `available(iOS = 16.0)`. This module follows the API of iOS 17: what a
// later iOS brought is not here, so the code takes the path it has for an older phone.
fun available(iOS: Double): Boolean {
    return iOS <= 17.0
}

fun type(of: Any): kotlin.reflect.KClass<out Any> {
    return of::class
}
