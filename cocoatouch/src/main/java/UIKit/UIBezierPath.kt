package UIKit

import Foundation.*
import UIKit.android.h
import UIKit.android.w
import UIKit.android.x0
import UIKit.android.y0
import android.graphics.Path
import android.graphics.RectF


// A path in points to build shapes with; cgPath is what a CAShapeLayer draws.
open class UIBezierPath {

    internal val path = Path()

    constructor()

    constructor(rect: CGRect) {
        path.addRect(rectF(rect), Path.Direction.CW)
    }

    constructor(roundedRect: CGRect, cornerRadius: CGFloat) {
        val radius = minOf(cornerRadius, minOf(roundedRect.w, roundedRect.h) / 2).toFloat()
        path.addRoundRect(rectF(roundedRect), radius, radius, Path.Direction.CW)
    }

    var lineWidth: CGFloat = 1.0

    val cgPath: CGPath
        get() {
            return CGPath(Path(path))
        }

    val bounds: CGRect
        get() {
            return cgPath.boundingBox
        }

    fun move(to: CGPoint) {
        path.moveTo(to.x.toFloat(), to.y.toFloat())
    }

    fun addLine(to: CGPoint) {
        path.lineTo(to.x.toFloat(), to.y.toFloat())
    }

    fun addCurve(to: CGPoint, controlPoint1: CGPoint, controlPoint2: CGPoint) {
        path.cubicTo(
            controlPoint1.x.toFloat(),
            controlPoint1.y.toFloat(),
            controlPoint2.x.toFloat(),
            controlPoint2.y.toFloat(),
            to.x.toFloat(),
            to.y.toFloat()
        )
    }

    fun addQuadCurve(to: CGPoint, controlPoint: CGPoint) {
        path.quadTo(controlPoint.x.toFloat(), controlPoint.y.toFloat(), to.x.toFloat(), to.y.toFloat())
    }

    fun addArc(withCenter: CGPoint, radius: CGFloat, startAngle: CGFloat, endAngle: CGFloat, clockwise: Boolean) {
        val oval = RectF(
            (withCenter.x - radius).toFloat(),
            (withCenter.y - radius).toFloat(),
            (withCenter.x + radius).toFloat(),
            (withCenter.y + radius).toFloat()
        )
        val start = Math.toDegrees(startAngle)
        var sweep = Math.toDegrees(endAngle - startAngle)
        // UIKit's y axis points down, so clockwise is a positive sweep, as on Android.
        if (clockwise && sweep < 0) {
            sweep += 360
        }
        if (!clockwise && sweep > 0) {
            sweep -= 360
        }
        path.arcTo(oval, start.toFloat(), sweep.toFloat(), false)
    }

    fun close() {
        path.close()
    }

    fun append(bezierPath: UIBezierPath) {
        path.addPath(bezierPath.path)
    }

    // Fills with the colour of UIColor.setFill() in the current graphics context.
    fun fill() {
        CGContext.current?.fill(path = this)
    }

    fun stroke() {
        CGContext.current?.stroke(path = this)
    }

    private fun rectF(rect: CGRect): RectF {
        return RectF(rect.x0.toFloat(), rect.y0.toFloat(), (rect.x0 + rect.w).toFloat(), (rect.y0 + rect.h).toFloat())
    }
}
