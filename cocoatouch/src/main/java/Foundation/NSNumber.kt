package Foundation


// NSNumber is any Kotlin number: `[NSNumber]` is a list of numbers, and `NSNumber(value = x)` is x.
typealias NSNumber = Number

fun NSNumber(value: Number): Number {
    return value
}
