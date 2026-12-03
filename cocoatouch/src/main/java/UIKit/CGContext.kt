package UIKit

import Foundation.*
import UIKit.android.h
import UIKit.android.w
import UIKit.android.x0
import UIKit.android.y0
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF


// A drawing context in points over an Android canvas: what draw(_:) and UIGraphicsImageRenderer
// draw into. UIColor.setFill() and UIImage.draw(in:) use the current one.
open class CGContext internal constructor(internal val canvas: Canvas) {

    // Set when the context draws on a bitmap of its own (`CGContext(data: ...)`), which makeImage() copies.
    internal var bitmap: Bitmap? = null
    private var isGray = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = android.graphics.Color.BLACK
    }

    fun setFillColor(color: CGColor) {
        fillPaint.color = color.argb()
    }

    fun setStrokeColor(color: CGColor) {
        strokePaint.color = color.argb()
    }

    fun setLineWidth(width: CGFloat) {
        strokePaint.strokeWidth = width.toFloat()
    }

    fun fill(rect: CGRect) {
        canvas.drawRect(rectF(rect), fillPaint)
    }

    fun stroke(rect: CGRect) {
        canvas.drawRect(rectF(rect), strokePaint)
    }

    fun fillEllipse(`in`: CGRect) {
        canvas.drawOval(rectF(`in`), fillPaint)
    }

    fun clear(rect: CGRect) {
        val paint = Paint()
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        canvas.drawRect(rectF(rect), paint)
    }

    fun saveGState() {
        canvas.save()
    }

    fun restoreGState() {
        canvas.restore()
    }

    fun translateBy(x: CGFloat, y: CGFloat) {
        canvas.translate(x.toFloat(), y.toFloat())
    }

    fun scaleBy(x: CGFloat, y: CGFloat) {
        canvas.scale(x.toFloat(), y.toFloat())
    }

    fun rotate(by: CGFloat) {
        canvas.rotate(Math.toDegrees(by).toFloat())
    }

    internal fun fill(path: UIBezierPath) {
        canvas.drawPath(path.path, fillPaint)
    }

    internal fun stroke(path: UIBezierPath) {
        strokePaint.strokeWidth = path.lineWidth.toFloat()
        canvas.drawPath(path.path, strokePaint)
    }

    // `context.draw(image, in: rect)`: the image, stretched over rect.
    fun draw(image: CGImage, `in`: CGRect) {
        canvas.drawBitmap(image.bitmap, null, rectF(`in`), null)
    }

    // The bitmap's bytes as they are now, row by row from the top: R, G, B, A for each pixel, or its
    // brightness alone in a gray context. A copy: writing to it changes nothing.
    val data: UnsafeMutableRawPointer?
        get() {
            val bitmap = bitmap ?: return null
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val bytes = ByteArray(if (isGray) pixels.size else pixels.size * 4)
            for (index in pixels.indices) {
                val pixel = pixels[index]
                val red = pixel shr 16 and 0xFF
                val green = pixel shr 8 and 0xFF
                val blue = pixel and 0xFF
                if (isGray) {
                    bytes[index] = ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
                    continue
                }
                bytes[index * 4] = red.toByte()
                bytes[index * 4 + 1] = green.toByte()
                bytes[index * 4 + 2] = blue.toByte()
                bytes[index * 4 + 3] = (pixel ushr 24).toByte()
            }
            return UnsafeMutableRawPointer(bytes)
        }

    fun makeImage(): CGImage? {
        val copy = bitmap?.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        return CGImage(copy)
    }

    private fun rectF(rect: CGRect): RectF {
        return RectF(rect.x0.toFloat(), rect.y0.toFloat(), (rect.x0 + rect.w).toFloat(), (rect.y0 + rect.h).toFloat())
    }

    companion object {

        private val stack = ThreadLocal<ArrayList<CGContext>>()

        // `CGContext(data: buffer.baseAddress, width:, height:, bitsPerComponent: 8, bytesPerRow: width * 4, space:, bitmapInfo:)`:
        // a context over a 4 bytes per pixel RGBA bitmap, started with the bytes given (null when the shape
        // is not that one). What is drawn is not written back into data. With a gray space, no data and
        // `bytesPerRow: width`, a context whose `data` is one byte of brightness per pixel.
        operator fun invoke(
            data: UnsafeMutableRawPointer?,
            width: Int,
            height: Int,
            bitsPerComponent: Int,
            bytesPerRow: Int,
            space: CGColorSpace?,
            bitmapInfo: Int
        ): CGContext? {
            val isGray = space?.isGray == true && data == null && bytesPerRow == width
            if (width <= 0 || height <= 0 || bitsPerComponent != 8 || (bytesPerRow != width * 4 && !isGray)) {
                return null
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            if (isGray) {
                // A gray context starts black, and what is drawn on it is opaque.
                bitmap.eraseColor(android.graphics.Color.BLACK)
            }
            if (data != null) {
                if (data.bytes.size < width * height * 4) {
                    return null
                }
                val pixels = data.bytes.copyOf(width * height * 4)
                // Android's ARGB_8888 is R, G, B, A in memory: Apple's RGBA order. A skipped alpha is opaque.
                if (bitmapInfo == CGImageAlphaInfo.noneSkipLast.rawValue || bitmapInfo == CGImageAlphaInfo.none.rawValue) {
                    for (index in 3 until pixels.size step 4) {
                        pixels[index] = -1
                    }
                }
                bitmap.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(pixels))
            }
            val context = CGContext(Canvas(bitmap))
            context.bitmap = bitmap
            context.isGray = isGray
            return context
        }

        internal val current: CGContext?
            get() {
                return stack.get()?.lastOrNull()
            }

        // A PDF context draws on one canvas per page: the new page's context takes the place of the
        // current one for the rest of the block.
        internal fun replaceCurrent(context: CGContext) {
            val contexts = stack.get() ?: return
            if (contexts.isEmpty()) {
                return
            }
            contexts[contexts.size - 1] = context
        }

        internal fun <T> withCurrent(context: CGContext, block: () -> T): T {
            val contexts = stack.get() ?: ArrayList<CGContext>().also { stack.set(it) }
            contexts.add(context)
            try {
                return block()
            } finally {
                contexts.removeAt(contexts.size - 1)
            }
        }
    }
}


// UIGraphicsGetCurrentContext().
fun UIGraphicsGetCurrentContext(): CGContext? {
    return CGContext.current
}
