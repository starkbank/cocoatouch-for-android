package UIKit

import kotlin.math.floor
import kotlin.math.min


open class CAKeyframeAnimation(keyPath: String? = null) : CAPropertyAnimation(keyPath) {

    // Numbers, spread evenly over the duration unless keyTimes says otherwise.
    var values: List<Any>? = null
    var keyTimes: List<Any>? = null
    var calculationMode: CAAnimationCalculationMode = CAAnimationCalculationMode.linear

    override fun value(elapsed: Double): Double? {
        val progress = progress(elapsed) ?: return null
        val numbers = values?.mapNotNull { numberValue(it) } ?: return null
        if (numbers.isEmpty()) {
            return null
        }
        if (numbers.size == 1) {
            return numbers[0]
        }
        val times = keyTimes?.mapNotNull { numberValue(it) }?.takeIf { it.size == numbers.size }
            ?: numbers.indices.map { it.toDouble() / (numbers.size - 1) }
        var segment = 0
        while (segment < numbers.size - 2 && progress > times[segment + 1]) {
            segment += 1
        }
        val span = times[segment + 1] - times[segment]
        val local = if (span <= 0) 1.0 else ((progress - times[segment]) / span).coerceIn(0.0, 1.0)
        if (calculationMode == CAAnimationCalculationMode.discrete) {
            return numbers[min(floor(progress * numbers.size).toInt(), numbers.size - 1)]
        }
        if (calculationMode == CAAnimationCalculationMode.cubic || calculationMode == CAAnimationCalculationMode.cubicPaced) {
            return catmullRom(numbers, segment, local)
        }
        return numbers[segment] + (numbers[segment + 1] - numbers[segment]) * local
    }

    // A smooth curve through every value, as the cubic mode draws it.
    private fun catmullRom(numbers: List<Double>, segment: Int, t: Double): Double {
        val p0 = numbers[maxOf(segment - 1, 0)]
        val p1 = numbers[segment]
        val p2 = numbers[segment + 1]
        val p3 = numbers[min(segment + 2, numbers.size - 1)]
        val t2 = t * t
        val t3 = t2 * t
        return 0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3)
    }

    override fun copyAnimation(): CAAnimation {
        val copy = CAKeyframeAnimation(keyPath)
        copyTiming(to = copy)
        copy.values = values
        copy.keyTimes = keyTimes
        copy.calculationMode = calculationMode
        return copy
    }
}


enum class CAAnimationCalculationMode(val rawValue: String) {
    linear("linear"),
    discrete("discrete"),
    paced("paced"),
    cubic("cubic"),
    cubicPaced("cubicPaced")
}
