package UIKit


enum class UIModalTransitionStyle(val rawValue: Int) {
    coverVertical(0),
    flipHorizontal(1),
    crossDissolve(2),
    partialCurl(3);

    companion object {
        operator fun invoke(rawValue: Int): UIModalTransitionStyle? = entries.firstOrNull { it.rawValue == rawValue }
    }
}
