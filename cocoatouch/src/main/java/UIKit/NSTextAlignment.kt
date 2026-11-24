package UIKit


// natural is left: the app is laid out left to right.
enum class NSTextAlignment(val rawValue: Int) {
    left(0),
    center(1),
    right(2),
    justified(3),
    natural(4);

    companion object {
        operator fun invoke(rawValue: Int): NSTextAlignment? = entries.firstOrNull { it.rawValue == rawValue }
    }
}
