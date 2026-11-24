package UIKit


// Swift's `UILayoutPriority(999)` and `UILayoutPriority(rawValue: 999)` both read the same here,
// whether the number is written as an Int, a Float or a Double.
data class UILayoutPriority(val rawValue: Float) : Comparable<UILayoutPriority> {

    constructor(rawValue: Int) : this(rawValue.toFloat())

    constructor(rawValue: Double) : this(rawValue.toFloat())

    override fun compareTo(other: UILayoutPriority): Int {
        return rawValue.compareTo(other.rawValue)
    }

    operator fun plus(value: Float): UILayoutPriority {
        return UILayoutPriority(rawValue + value)
    }

    operator fun plus(value: Int): UILayoutPriority {
        return UILayoutPriority(rawValue + value)
    }

    operator fun minus(value: Float): UILayoutPriority {
        return UILayoutPriority(rawValue - value)
    }

    operator fun minus(value: Int): UILayoutPriority {
        return UILayoutPriority(rawValue - value)
    }

    companion object {

        val required: UILayoutPriority
            get() = UILayoutPriority(1000f)

        val defaultHigh: UILayoutPriority
            get() = UILayoutPriority(750f)

        val dragThatCanResizeScene: UILayoutPriority
            get() = UILayoutPriority(510f)

        val sceneSizeStayPut: UILayoutPriority
            get() = UILayoutPriority(500f)

        val dragThatCannotResizeScene: UILayoutPriority
            get() = UILayoutPriority(490f)

        val defaultLow: UILayoutPriority
            get() = UILayoutPriority(250f)

        val fittingSizeLevel: UILayoutPriority
            get() = UILayoutPriority(50f)
    }
}
