package UIKit


// `default` is dark text in the app's light appearance.
enum class UIStatusBarStyle(val rawValue: Int) {
    default(0),
    lightContent(1),
    darkContent(3);

    companion object {
        operator fun invoke(rawValue: Int): UIStatusBarStyle? = entries.firstOrNull { it.rawValue == rawValue }
    }
}
