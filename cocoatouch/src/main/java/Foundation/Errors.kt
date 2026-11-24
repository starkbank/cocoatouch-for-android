package Foundation


// Swift's `Error` is any thrown value. Every Kotlin throwable the app can catch is an Exception,
// so `catch (error: Error)` reads as Swift's bare `catch`. A custom error type extends it:
// `private class NotOpened : Error()`.
typealias Error = Exception


// `try? f()`. Kotlin has no checked exceptions, so this is the only place a failure is swallowed.
inline fun <T> tryOrNull(block: () -> T): T? {
    return try {
        block()
    } catch (error: Exception) {
        null
    }
}
