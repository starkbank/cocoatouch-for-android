package UIKit.android

import UIKit.UIActivityIndicatorView
import UIKit.UIScreen
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin


// The spokes of a UIActivityIndicatorView: the brightest one steps round once a second, the others
// fading behind it, drawn centred in the view at the style's size.
@SuppressLint("ViewConstructor")
internal class UIActivityIndicatorSpinner(context: Context, private val indicator: UIActivityIndicatorView) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun animationDidChange() {
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val scale = UIScreen.main.scale.toFloat()
        val side = indicator.intrinsicContentSize.width.toFloat() * scale
        val radius = min(side, min(width.toFloat(), height.toFloat()).takeIf { it > 0f } ?: side) / 2f
        val centerX = width / 2f
        val centerY = height / 2f
        val step = if (indicator.isAnimating) ((SystemClock.uptimeMillis() / stepMillis) % spokes).toInt() else 0
        val color = indicator.color.cgColor.argb()
        paint.strokeWidth = radius * 0.22f
        for (index in 0 until spokes) {
            // The spoke `step` is the brightest; those behind it fade.
            val age = (step - index + spokes) % spokes
            val alpha = 1f - age * (0.7f / spokes)
            paint.color = color
            paint.alpha = ((color ushr 24) * alpha).toInt()
            val angle = Math.toRadians((index * 360.0 / spokes) - 90.0)
            val inner = radius * 0.5f
            val outer = radius * 0.92f
            canvas.drawLine(
                centerX + (cos(angle) * inner).toFloat(),
                centerY + (sin(angle) * inner).toFloat(),
                centerX + (cos(angle) * outer).toFloat(),
                centerY + (sin(angle) * outer).toFloat(),
                paint
            )
        }
        if (indicator.isAnimating && isAttachedToWindow) {
            postInvalidateDelayed(stepMillis)
        }
    }

    private companion object {
        const val spokes = 8
        const val stepMillis = 125L
    }
}
