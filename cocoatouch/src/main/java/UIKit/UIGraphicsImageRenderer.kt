package UIKit

import Foundation.*
import UIKit.android.makeData
import UIKit.android.makeRect
import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt


// Draws into a new bitmap of size points at format.scale pixels per point; the block draws in
// points through its context (and UIColor.setFill(), UIImage.draw(in:)).
open class UIGraphicsImageRenderer(
    val size: CGSize,
    val format: UIGraphicsImageRendererFormat = UIGraphicsImageRendererFormat()
) {

    open fun image(actions: (UIGraphicsImageRendererContext) -> Unit): UIImage {
        return UIImage.from(render(actions), format.scale)
    }

    open fun pngData(actions: (UIGraphicsImageRendererContext) -> Unit): Data {
        return encode(render(actions), Bitmap.CompressFormat.PNG, 100)
    }

    open fun jpegData(withCompressionQuality: CGFloat, actions: (UIGraphicsImageRendererContext) -> Unit): Data {
        val quality = (withCompressionQuality.coerceIn(0.0, 1.0) * 100).roundToInt()
        return encode(render(actions), Bitmap.CompressFormat.JPEG, quality)
    }

    private fun render(actions: (UIGraphicsImageRendererContext) -> Unit): Bitmap {
        val scale = format.scale
        val width = max(ceil(size.width * scale).toInt(), 1)
        val height = max(ceil(size.height * scale).toInt(), 1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (format.opaque) {
            bitmap.eraseColor(android.graphics.Color.BLACK)
        }
        val canvas = Canvas(bitmap)
        canvas.scale(scale.toFloat(), scale.toFloat())
        val context = UIGraphicsImageRendererContext(CGContext(canvas), format)
        CGContext.withCurrent(context.cgContext) {
            actions(context)
        }
        return bitmap
    }

    private fun encode(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): Data {
        val output = ByteArrayOutputStream()
        bitmap.compress(format, quality, output)
        return makeData(output.toByteArray())
    }
}


open class UIGraphicsImageRendererFormat {

    // Pixels per point; the screen's unless set (`format.scale = 1`).
    open var scale: CGFloat = UIScreen.main.scale
    open var opaque: Boolean = false

    companion object {
        fun `default`(): UIGraphicsImageRendererFormat {
            return UIGraphicsImageRendererFormat()
        }
    }
}


open class UIGraphicsImageRendererContext internal constructor(
    val cgContext: CGContext,
    val format: UIGraphicsImageRendererFormat
) {

    // Fills with the colour of the last UIColor.setFill().
    open fun fill(rect: CGRect) {
        cgContext.fill(rect)
    }

    open fun stroke(rect: CGRect) {
        cgContext.stroke(rect)
    }
}
