package UIKit.android

import UIKit.CACornerMask
import UIKit.CALayer
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt


// Draws CALayer properties on an Android canvas, in pixels (scale pixels per point).
internal object LayerRenderer {

    fun argb(vector: DoubleArray): Int {
        return Color.argb(
            channel(vector[3]),
            channel(vector[0]),
            channel(vector[1]),
            channel(vector[2])
        )
    }

    private fun channel(value: Double): Int {
        return (value.coerceIn(0.0, 1.0) * 255).roundToInt()
    }

    // The bounds' outline with the layer's rounded corners (only the masked ones).
    fun roundedRect(path: Path, rect: RectF, left: Float, top: Float, right: Float, bottom: Float, radius: Float, corners: CACornerMask) {
        path.reset()
        rect.set(left, top, right, bottom)
        val r = max(0f, min(radius, min(right - left, bottom - top) / 2))
        if (r <= 0f) {
            path.addRect(rect, Path.Direction.CW)
            return
        }
        val topLeft = if (corners.contains(CACornerMask.layerMinXMinYCorner)) r else 0f
        val topRight = if (corners.contains(CACornerMask.layerMaxXMinYCorner)) r else 0f
        val bottomRight = if (corners.contains(CACornerMask.layerMaxXMaxYCorner)) r else 0f
        val bottomLeft = if (corners.contains(CACornerMask.layerMinXMaxYCorner)) r else 0f
        val radii = floatArrayOf(topLeft, topLeft, topRight, topRight, bottomRight, bottomRight, bottomLeft, bottomLeft)
        path.addRoundRect(rect, radii, Path.Direction.CW)
    }

    // The shadow of the layer's shape (or its shadowPath), offset and blurred. A layer that masks
    // its bounds casts none, as on iOS.
    fun drawShadow(canvas: Canvas, layer: CALayer, shape: Path, background: DoubleArray, scale: Double, paint: Paint) {
        val color = layer.shadowColor ?: return
        if (layer.shadowOpacity <= 0f || layer.masksToBounds) {
            return
        }
        val custom = layer.shadowPath
        if (custom == null && background[3] <= 0) {
            return
        }
        val outline = if (custom != null) custom.scaled(scale) else shape
        val vector = color.vector()
        vector[3] = vector[3] * layer.shadowOpacity
        paint.reset()
        paint.isAntiAlias = true
        paint.color = argb(vector)
        val blur = (layer.shadowRadius * scale).toFloat()
        if (blur > 0f) {
            paint.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        val saved = canvas.save()
        canvas.translate((layer.shadowOffset.width * scale).toFloat(), (layer.shadowOffset.height * scale).toFloat())
        canvas.drawPath(outline, paint)
        canvas.restoreToCount(saved)
        paint.maskFilter = null
    }

    // The border is drawn inside the bounds, over the content, as on iOS.
    fun drawBorder(canvas: Canvas, layer: CALayer, width: Float, height: Float, radius: Float, scale: Double, paint: Paint) {
        val color = layer.borderColor ?: return
        val borderWidth = (layer.borderWidth * scale).toFloat()
        if (borderWidth <= 0f) {
            return
        }
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = borderWidth
        paint.color = argb(color.vector())
        val inset = borderWidth / 2
        val path = Path()
        roundedRect(path, RectF(), inset, inset, width - inset, height - inset, max(radius - inset, 0f), layer.maskedCorners)
        canvas.drawPath(path, paint)
    }

    // A layer that belongs to no view, with its sublayers. offsetX/offsetY (points) move from the
    // superlayer's bounds coordinates to the canvas origin.
    fun draw(canvas: Canvas, layer: CALayer, scale: Double, offsetX: Double, offsetY: Double, now: Double) {
        if (layer.isHidden) {
            return
        }
        val opacity = layer.animatedValue("opacity", now) ?: layer.opacity.toDouble()
        if (opacity <= 0.0) {
            return
        }
        val s = scale.toFloat()
        val transform = decomposeTransform(layer.affineTransform())
        val scaleBoth = layer.animatedValue("transform.scale", now)
        val tx = layer.animatedValue("transform.translation.x", now) ?: transform[0]
        val ty = layer.animatedValue("transform.translation.y", now) ?: transform[1]
        val sx = layer.animatedValue("transform.scale.x", now) ?: scaleBoth ?: transform[2]
        val sy = layer.animatedValue("transform.scale.y", now) ?: scaleBoth ?: transform[3]
        val rotation = layer.animatedValue("transform.rotation.z", now) ?: layer.animatedValue("transform.rotation", now) ?: transform[4]
        val width = (layer.boundsWidth * scale).toFloat()
        val height = (layer.boundsHeight * scale).toFloat()
        val saved = canvas.save()
        canvas.translate(((layer.positionX + offsetX + tx) * scale).toFloat(), ((layer.positionY + offsetY + ty) * scale).toFloat())
        canvas.rotate(Math.toDegrees(rotation).toFloat())
        canvas.scale(sx.toFloat(), sy.toFloat())
        canvas.translate(-width / 2, -height / 2)
        if (opacity < 1.0) {
            canvas.saveLayerAlpha(null, (opacity * 255).roundToInt())
        }
        val path = Path()
        val radius = (layer.cornerRadius * s).toFloat()
        roundedRect(path, RectF(), 0f, 0f, width, height, radius, layer.maskedCorners)
        val clipSave = canvas.save()
        if (layer.masksToBounds) {
            canvas.clipPath(path)
        }
        val background = layer.backgroundColor
        if (background != null) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = argb(background.vector())
            canvas.drawPath(path, paint)
        }
        layer.drawContents(canvas, scale)
        for (sublayer in layer.sublayerList.toList()) {
            draw(canvas, sublayer, scale, -layer.boundsX, -layer.boundsY, now)
        }
        canvas.restoreToCount(clipSave)
        drawBorder(canvas, layer, width, height, radius, scale, Paint(Paint.ANTI_ALIAS_FLAG))
        canvas.restoreToCount(saved)
    }
}
