package UIKit

import kotlin.math.abs


// A cubic Bézier from (0, 0) to (1, 1) that maps time to progress.
class CAMediaTimingFunction(
    controlPoints: Float,
    private val c1y: Float,
    private val c2x: Float,
    private val c2y: Float
) {

    private val c1x = controlPoints

    constructor(name: CAMediaTimingFunctionName) : this(
        name.points[0],
        name.points[1],
        name.points[2],
        name.points[3]
    )

    // The progress at time t (0...1): x(s) = t solved by Newton's method, then y(s).
    internal fun solve(t: Double): Double {
        if (t <= 0) {
            return 0.0
        }
        if (t >= 1) {
            return 1.0
        }
        var s = t
        for (step in 0 until 8) {
            val x = bezier(s, c1x.toDouble(), c2x.toDouble()) - t
            if (abs(x) < 1e-6) {
                break
            }
            val slope = slope(s, c1x.toDouble(), c2x.toDouble())
            if (abs(slope) < 1e-6) {
                break
            }
            s -= x / slope
        }
        s = s.coerceIn(0.0, 1.0)
        return bezier(s, c1y.toDouble(), c2y.toDouble())
    }

    private fun bezier(s: Double, p1: Double, p2: Double): Double {
        val inverse = 1 - s
        return 3 * inverse * inverse * s * p1 + 3 * inverse * s * s * p2 + s * s * s
    }

    private fun slope(s: Double, p1: Double, p2: Double): Double {
        val inverse = 1 - s
        return 3 * inverse * inverse * p1 + 6 * inverse * s * (p2 - p1) + 3 * s * s * (1 - p2)
    }
}


enum class CAMediaTimingFunctionName(val rawValue: String, internal val points: FloatArray) {
    linear("linear", floatArrayOf(0f, 0f, 1f, 1f)),
    easeIn("easeIn", floatArrayOf(0.42f, 0f, 1f, 1f)),
    easeOut("easeOut", floatArrayOf(0f, 0f, 0.58f, 1f)),
    easeInEaseOut("easeInEaseOut", floatArrayOf(0.42f, 0f, 0.58f, 1f)),
    default("default", floatArrayOf(0.25f, 0.1f, 0.25f, 1f))
}
