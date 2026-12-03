package UIKit


// Apple's raw values. `automatic` resolves to `pageSheet` when presented, as on an iPhone.
enum class UIModalPresentationStyle(val rawValue: Int) {
    fullScreen(0),
    pageSheet(1),
    formSheet(2),
    currentContext(3),
    custom(4),
    overFullScreen(5),
    overCurrentContext(6),
    popover(7),
    none(-1),
    automatic(-2);

    companion object {
        operator fun invoke(rawValue: Int): UIModalPresentationStyle? = entries.firstOrNull { it.rawValue == rawValue }
    }
}
