package UIKit.android

import Foundation.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt


// What a UIImage draws from: decoded pixels, or a vector (SVG, PDF) drawn at the size it is shown.
internal sealed class ImageSource {

    // The natural size in points.
    abstract val width: Double
    abstract val height: Double

    // Draws into dst (pixels of canvas); tint replaces the colours, keeping alpha (a template).
    abstract fun draw(canvas: Canvas, dst: RectF, tint: Int?)

    // `UIImage()`: an image with no pixels and no size.
    object Empty : ImageSource() {

        override val width: Double
            get() = 0.0

        override val height: Double
            get() = 0.0

        override fun draw(canvas: Canvas, dst: RectF, tint: Int?) {
        }
    }

    class Raster(val bitmap: Bitmap, val scale: Double) : ImageSource() {

        override val width: Double
            get() = bitmap.width / scale

        override val height: Double
            get() = bitmap.height / scale

        override fun draw(canvas: Canvas, dst: RectF, tint: Int?) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            if (tint != null) {
                paint.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(bitmap, null, dst, paint)
        }
    }

    class Svg(val document: SvgDocument, private val pointWidth: Double? = null, private val pointHeight: Double? = null) : ImageSource() {

        override val width: Double
            get() = pointWidth ?: document.width.toDouble()

        override val height: Double
            get() = pointHeight ?: document.height.toDouble()

        override fun draw(canvas: Canvas, dst: RectF, tint: Int?) {
            document.draw(canvas, dst, tint)
        }
    }

    // A PDF's first page, rendered again whenever it is drawn at a new pixel size.
    class Pdf(private val bytes: ByteArray, override val width: Double, override val height: Double) : ImageSource() {

        private var cached: Bitmap? = null

        override fun draw(canvas: Canvas, dst: RectF, tint: Int?) {
            val pixelsWide = max(dst.width().roundToInt(), 1)
            val pixelsHigh = max(dst.height().roundToInt(), 1)
            val bitmap = cached?.takeIf { it.width == pixelsWide && it.height == pixelsHigh }
                ?: render(bytes, pixelsWide, pixelsHigh)?.also { cached = it }
                ?: return
            Raster(bitmap, 1.0).draw(canvas, dst, tint)
        }
    }

    companion object {

        fun decode(bytes: ByteArray, scale: Double): Raster? {
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            return Raster(bitmap, scale)
        }

        fun svg(bytes: ByteArray): Svg? {
            val document = SvgDocument.parse(bytes.toString(Charsets.UTF_8)) ?: return null
            return Svg(document)
        }

        fun pdf(bytes: ByteArray): Pdf? {
            val size = pageSize(bytes) ?: return null
            return Pdf(bytes, size[0], size[1])
        }

        // The first page's MediaBox, read from the bytes (no temporary file, and it works where
        // PdfRenderer does not); PdfRenderer when the box is not written plainly.
        private fun pageSize(bytes: ByteArray): DoubleArray? {
            val box = mediaBox.find(String(bytes, Charsets.ISO_8859_1))
            if (box != null) {
                val (left, bottom, right, top) = box.destructured
                val width = right.toDouble() - left.toDouble()
                val height = top.toDouble() - bottom.toDouble()
                if (width > 0 && height > 0) {
                    return doubleArrayOf(width, height)
                }
            }
            return withPage(bytes) { page -> doubleArrayOf(page.width.toDouble(), page.height.toDouble()) }
        }

        private val mediaBox = Regex("/MediaBox\\s*\\[\\s*(-?[\\d.]+)\\s+(-?[\\d.]+)\\s+(-?[\\d.]+)\\s+(-?[\\d.]+)\\s*\\]")

        fun render(bytes: ByteArray, width: Int, height: Int): Bitmap? {
            return withPage(bytes) { page ->
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.TRANSPARENT)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                premultiplied(bitmap)
            }
        }

        // PdfRenderer (pdfium) writes straight colour, not premultiplied by alpha as Android's bitmaps
        // hold it: wherever a page is see-through its colour then shows as if opaque (the light box
        // behind the soft-masked Mastercard logo on a dark card). Read as straight, made again
        // premultiplied.
        private fun premultiplied(rendered: Bitmap): Bitmap {
            val width = rendered.width
            val height = rendered.height
            rendered.isPremultiplied = false
            val colors = IntArray(width * height)
            rendered.getPixels(colors, 0, width, 0, 0, width, height)
            rendered.recycle()
            return Bitmap.createBitmap(colors, width, height, Bitmap.Config.ARGB_8888)
        }

        // PdfRenderer reads a file descriptor: the bytes go through a file in the cache folder.
        private fun <T> withPage(bytes: ByteArray, block: (PdfRenderer.Page) -> T): T? {
            if (!AndroidRuntime.isConfigured) {
                return null
            }
            return runCatching {
                val file = File.createTempFile("uiimage", ".pdf", AndroidRuntime.context.cacheDir)
                try {
                    file.writeBytes(bytes)
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                        PdfRenderer(descriptor).use { renderer ->
                            renderer.openPage(0).use { page -> block(page) }
                        }
                    }
                } finally {
                    file.delete()
                }
            }.getOrNull()
        }
    }
}
