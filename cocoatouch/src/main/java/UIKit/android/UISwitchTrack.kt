package UIKit.android

import UIKit.UIColor
import UIKit.UISwitch
import UIKit.UIScreen
import UIKit.UITraitCollection
import UIKit.UIUserInterfaceStyle
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View


// What a UISwitch draws: the 51 x 31 track, green (or onTintColor) when on, and the white thumb
// that slides between its ends. Drawn centred in the view, as UIKit keeps the switch's own size.
@SuppressLint("ViewConstructor")
internal class UISwitchTrack(context: Context, private val toggle: UISwitch) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var position = if (toggle.isOn) 1f else 0f
    private var animator: ValueAnimator? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun moveThumb(animated: Boolean) {
        animator?.cancel()
        animator = null
        val target = if (toggle.isOn) 1f else 0f
        if (!animated || !isAttachedToWindow) {
            position = target
            invalidate()
            return
        }
        val slide = ValueAnimator.ofFloat(position, target)
        slide.duration = 250
        slide.addUpdateListener {
            position = it.animatedValue as Float
            invalidate()
        }
        animator = slide
        slide.start()
    }

    override fun onDraw(canvas: Canvas) {
        val scale = UIScreen.main.scale.toFloat()
        val trackWidth = 51f * scale
        val trackHeight = 31f * scale
        val left = (width - trackWidth) / 2f
        val top = (height - trackHeight) / 2f
        val alpha = if (toggle.isEnabled) 1f else 0.5f
        val on = TextRendering.argb(toggle.onTintColor ?: green)
        val off = TextRendering.argb(if (toggle.traitCollection.userInterfaceStyle == UIUserInterfaceStyle.dark) offDark else offLight)
        paint.style = Paint.Style.FILL
        paint.color = blend(off, on, position)
        paint.alpha = (paint.alpha * alpha).toInt()
        rect.set(left, top, left + trackWidth, top + trackHeight)
        canvas.drawRoundRect(rect, trackHeight / 2f, trackHeight / 2f, paint)
        val inset = 2f * scale
        val thumb = trackHeight - inset * 2
        val thumbLeft = left + inset + (trackWidth - inset * 2 - thumb) * position
        paint.color = TextRendering.argb(toggle.thumbTintColor ?: UIColor.white)
        paint.alpha = (paint.alpha * alpha).toInt()
        paint.setShadowLayer(3f * scale, 0f, 1.5f * scale, 0x26000000)
        rect.set(thumbLeft, top + inset, thumbLeft + thumb, top + inset + thumb)
        canvas.drawOval(rect, paint)
        paint.clearShadowLayer()
    }

    private fun blend(from: Int, to: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * amount).toInt() and 0xFF
        }
        return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private companion object {
        val green = UIColor(red = 52.0 / 255, green = 199.0 / 255, blue = 89.0 / 255, alpha = 1.0)
        val offLight = UIColor(red = 233.0 / 255, green = 233.0 / 255, blue = 234.0 / 255, alpha = 1.0)
        val offDark = UIColor(red = 57.0 / 255, green = 57.0 / 255, blue = 61.0 / 255, alpha = 1.0)
    }
}
