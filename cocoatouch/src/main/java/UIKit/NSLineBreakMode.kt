package UIKit


enum class NSLineBreakMode(val rawValue: Int) {
    byWordWrapping(0),
    byCharWrapping(1),
    byClipping(2),
    byTruncatingHead(3),
    byTruncatingTail(4),
    byTruncatingMiddle(5);

    companion object {
        operator fun invoke(rawValue: Int): NSLineBreakMode? = entries.firstOrNull { it.rawValue == rawValue }
    }
}
