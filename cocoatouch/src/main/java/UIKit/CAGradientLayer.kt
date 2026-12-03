package UIKit

import Foundation.*
import UIKit.android.boundPoint
import UIKit.android.makePoint
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader


open class CAGradientLayer : CALayer() {

    // CGColors, in order.
    var colors: List<Any>? = null
        set(value) {
            field = value
            changed("colors")
        }

    // Numbers from 0 to 1, one per colour; null spreads them evenly.
    var locations: List<Any>? = null
        set(value) {
            field = value
            changed("locations")
        }

    private var startPointStorage: CGPoint = makePoint(0.5, 0.0)
    private var endPointStorage: CGPoint = makePoint(0.5, 1.0)

    var startPoint: CGPoint
        get() {
            return boundPoint(startPointStorage.copy()) { startPoint = it }
        }
        set(value) {
            startPointStorage = value.copy()
            changed("startPoint")
        }

    var endPoint: CGPoint
        get() {
            return boundPoint(endPointStorage.copy()) { endPoint = it }
        }
        set(value) {
            endPointStorage = value.copy()
            changed("endPoint")
        }

    var type: CAGradientLayerType = CAGradientLayerType.axial
        set(value) {
            field = value
            changed("type")
        }

    override fun drawContents(canvas: Canvas, scale: Double) {
        val colors = colors?.mapNotNull { (it as? CGColor)?.argb() ?: (it as? UIColor)?.cgColor?.argb() } ?: return
        if (colors.isEmpty()) {
            return
        }
        val stops = colors.toIntArray()
        val all = if (stops.size == 1) intArrayOf(stops[0], stops[0]) else stops
        val positions = locations?.mapNotNull { numberValue(it)?.toFloat() }?.takeIf { it.size == all.size }?.toFloatArray()
        val width = (boundsWidth * scale).toFloat()
        val height = (boundsHeight * scale).toFloat()
        val x0 = (startPointStorage.x * width).toFloat()
        val y0 = (startPointStorage.y * height).toFloat()
        val x1 = (endPointStorage.x * width).toFloat()
        val y1 = (endPointStorage.y * height).toFloat()
        val shader = if (type == CAGradientLayerType.radial) {
            val radius = kotlin.math.hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat().coerceAtLeast(0.001f)
            RadialGradient(x0, y0, radius, all, positions, Shader.TileMode.CLAMP)
        } else {
            LinearGradient(x0, y0, x1, y1, all, positions, Shader.TileMode.CLAMP)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = shader
        canvas.drawRect(0f, 0f, width, height, paint)
    }
}


enum class CAGradientLayerType(val rawValue: String) {
    axial("axial"),
    radial("radial")
}
