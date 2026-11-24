package UIKit.android

import UIKit.UILabel
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.View


// What a UILabel shows: its text laid out by the label, centred vertically in the bounds as UIKit
// draws a label, clipped to them.
@SuppressLint("ViewConstructor")
internal class UILabelTextView(context: Context, private val label: UILabel) : View(context) {

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val layout = label.drawingLayout(width, height) ?: return
        val paint = layout.paint
        paint.color = TextRendering.argb(label.drawingColor())
        val top = (height - layout.height) / 2f
        val saved = canvas.save()
        canvas.clipRect(0, 0, width, height)
        canvas.translate(0f, maxOf(top, 0f))
        layout.draw(canvas)
        canvas.restoreToCount(saved)
    }
}
