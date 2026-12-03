package UIKit.android

import UIKit.UIImageView
import UIKit.UIScreen
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.View


// What a UIImageView shows: its image drawn where the image view's contentMode puts it.
@SuppressLint("ViewConstructor")
internal class UIImageViewContent(context: Context, private val imageView: UIImageView) : View(context) {

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val image = imageView.shownImage() ?: return
        val rect = imageView.imageRect(width.toFloat(), height.toFloat(), UIScreen.main.scale) ?: return
        image.draw(canvas, rect, imageView.tintColor)
    }
}
