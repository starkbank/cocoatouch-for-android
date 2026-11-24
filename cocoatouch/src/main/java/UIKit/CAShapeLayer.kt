package UIKit

import Foundation.*
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure


open class CAShapeLayer : CALayer() {

    var path: CGPath? = null
        set(value) {
            field = value
            changed("path")
        }

    // Opaque black, as on iOS.
    var fillColor: CGColor? = CGColor(0.0, 0.0, 0.0, 1.0)
        set(value) {
            field = value
            changed("fillColor")
        }

    var fillRule: CAShapeLayerFillRule = CAShapeLayerFillRule.nonZero
        set(value) {
            field = value
            changed("fillRule")
        }

    var strokeColor: CGColor? = null
        set(value) {
            field = value
            changed("strokeColor")
        }

    var lineWidth: CGFloat = 1.0
        set(value) {
            field = value
            changed("lineWidth")
        }

    // Numbers (Int, Double, NSNumber): lengths of dash and gap, in points.
    var lineDashPattern: List<Any>? = null
        set(value) {
            field = value
            changed("lineDashPattern")
        }

    var lineDashPhase: CGFloat = 0.0
        set(value) {
            field = value
            changed("lineDashPhase")
        }

    var lineCap: CAShapeLayerLineCap = CAShapeLayerLineCap.butt
        set(value) {
            field = value
            changed("lineCap")
        }

    var lineJoin: CAShapeLayerLineJoin = CAShapeLayerLineJoin.miter
        set(value) {
            field = value
            changed("lineJoin")
        }

    var strokeStart: CGFloat = 0.0
        set(value) {
            field = value
            changed("strokeStart")
        }

    var strokeEnd: CGFloat = 1.0
        set(value) {
            field = value
            changed("strokeEnd")
        }

    override fun drawContents(canvas: Canvas, scale: Double) {
        val source = path ?: return
        val pixels = source.scaled(scale)
        pixels.fillType = if (fillRule == CAShapeLayerFillRule.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        val fill = fillColor
        if (fill != null && fill.alpha > 0) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = fill.argb()
            canvas.drawPath(pixels, paint)
        }
        val stroke = strokeColor ?: return
        if (lineWidth <= 0 || stroke.alpha <= 0) {
            return
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.color = stroke.argb()
        paint.strokeWidth = (lineWidth * scale).toFloat()
        paint.strokeCap = when (lineCap) {
            CAShapeLayerLineCap.round -> Paint.Cap.ROUND
            CAShapeLayerLineCap.square -> Paint.Cap.SQUARE
            else -> Paint.Cap.BUTT
        }
        paint.strokeJoin = when (lineJoin) {
            CAShapeLayerLineJoin.round -> Paint.Join.ROUND
            CAShapeLayerLineJoin.bevel -> Paint.Join.BEVEL
            else -> Paint.Join.MITER
        }
        val dashes = lineDashPattern?.mapNotNull { numberValue(it) }?.map { (it * scale).toFloat() }
        if (dashes != null && dashes.size >= 2) {
            val even = if (dashes.size % 2 == 0) dashes else dashes + dashes
            paint.pathEffect = DashPathEffect(even.toFloatArray(), (lineDashPhase * scale).toFloat())
        }
        canvas.drawPath(trimmed(pixels), paint)
    }

    private fun trimmed(path: Path): Path {
        if (strokeStart <= 0.0 && strokeEnd >= 1.0) {
            return path
        }
        val measure = PathMeasure(path, false)
        val result = Path()
        do {
            val length = measure.length
            measure.getSegment((strokeStart * length).toFloat(), (strokeEnd * length).toFloat(), result, true)
        } while (measure.nextContour())
        return result
    }
}


enum class CAShapeLayerFillRule(val rawValue: String) {
    nonZero("non-zero"),
    evenOdd("even-odd")
}


enum class CAShapeLayerLineCap(val rawValue: String) {
    butt("butt"),
    round("round"),
    square("square")
}


enum class CAShapeLayerLineJoin(val rawValue: String) {
    miter("miter"),
    round("round"),
    bevel("bevel")
}


// A number from a Swift [NSNumber] or [CGFloat] literal list, whatever Kotlin type it arrived as.
internal fun numberValue(value: Any?): Double? {
    if (value is Number) {
        return value.toDouble()
    }
    if (value == null) {
        return null
    }
    return runCatching { value.javaClass.getMethod("getDoubleValue").invoke(value) as? Double }.getOrNull()
}
