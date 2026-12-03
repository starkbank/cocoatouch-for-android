package UIKit


open class CABasicAnimation(keyPath: String? = null) : CAPropertyAnimation(keyPath) {

    // Numbers: Swift writes `slide.fromValue = 0`.
    var fromValue: Any? = null
    var toValue: Any? = null
    var byValue: Any? = null

    override fun value(elapsed: Double): Double? {
        val progress = progress(elapsed) ?: return null
        val from = numberValue(fromValue) ?: 0.0
        val to = numberValue(toValue) ?: (from + (numberValue(byValue) ?: 0.0))
        return from + (to - from) * progress
    }

    override fun copyAnimation(): CAAnimation {
        val copy = CABasicAnimation(keyPath)
        copyTiming(to = copy)
        copy.fromValue = fromValue
        copy.toValue = toValue
        copy.byValue = byValue
        return copy
    }
}
