package PDFKit

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.util.LruCache
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.OverScroller
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt


// PDFView's Android view: the pages stacked, each inside its page break margins, over the PDFView's
// background (the view's own, drawn under this one), drawn from bitmaps rendered at the zoom on screen
// (a few kept), with a soft shadow when asked. Scrolls, flings, pinches and double taps.
@SuppressLint("ViewConstructor")
internal class PDFPagesWidget(context: Context) : View(context) {

    var document: PDFDocument? = null
        set(value) {
            field = value
            pageSizes = try {
                value?.withRenderer { renderer -> (0 until renderer.pageCount).map { index -> renderer.openPage(index).use { floatArrayOf(it.width.toFloat(), it.height.toFloat()) } } } ?: listOf()
            } catch (error: Throwable) {
                listOf()
            }
            bitmaps.evictAll()
            zoom = 1f
            scrollTo(0, 0)
            invalidate()
        }

    var autoScales = false
        set(value) {
            field = value
            invalidate()
        }

    var minimumZoom = 1f
    var maximumZoom = 4f

    // Pixels around each page: two pages are apart by one's bottom plus the next one's top.
    var margins = RectF(0f, 0f, 0f, 0f)
        set(value) {
            field = value
            invalidate()
        }

    var pageShadows = true
        set(value) {
            field = value
            invalidate()
        }

    private var pageSizes: List<FloatArray> = listOf()
    private var zoom = 1f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint().apply { color = Color.argb(46, 0, 0, 0) }
    private val scroller = OverScroller(context)
    private val bitmaps = object : LruCache<Int, Bitmap>(4) {}
    private var renderedWidth = 0

    // Points of the PDF (1/72 inch) to pixels at zoom 1: the view's width when scaling to fit,
    // otherwise one PDF point per UIKit point.
    private val baseScale: Float
        get() {
            val widest = pageSizes.maxOfOrNull { it[0] } ?: return 1f
            if (autoScales && widest > 0 && width > 0) {
                return (width - margins.left - margins.right) / widest
            }
            return resources.displayMetrics.density
        }

    private fun pageRects(): List<RectF> {
        val scale = baseScale * zoom
        val contentWidth = contentWidth()
        var top = margins.top
        return pageSizes.map { size ->
            val width = size[0] * scale
            val height = size[1] * scale
            val left = max(margins.left, (contentWidth - width) / 2)
            val rect = RectF(left, top, left + width, top + height)
            top += height + margins.bottom + margins.top
            rect
        }
    }

    private fun contentWidth(): Float {
        val widest = (pageSizes.maxOfOrNull { it[0] } ?: 0f) * baseScale * zoom
        return max(width.toFloat(), widest + margins.left + margins.right)
    }

    private fun contentHeight(): Float {
        val scale = baseScale * zoom
        return pageSizes.sumOf { (margins.top + it[1] * scale + margins.bottom).toDouble() }.toFloat()
    }

    private fun maxScrollX(): Int {
        return max((contentWidth() - width).roundToInt(), 0)
    }

    private fun maxScrollY(): Int {
        return max((contentHeight() - height).roundToInt(), 0)
    }

    override fun onDraw(canvas: Canvas) {
        val visible = RectF(scrollX.toFloat(), scrollY.toFloat(), (scrollX + width).toFloat(), (scrollY + height).toFloat())
        val rects = pageRects()
        val renderWidth = rects.maxOfOrNull { it.width().roundToInt() } ?: 0
        if (renderWidth != renderedWidth) {
            renderedWidth = renderWidth
            bitmaps.evictAll()
        }
        paint.color = Color.WHITE
        for ((index, rect) in rects.withIndex()) {
            if (!RectF.intersects(rect, visible)) {
                continue
            }
            if (pageShadows) {
                val offset = 2f * resources.displayMetrics.density
                canvas.drawRect(rect.left, rect.top + offset, rect.right + offset / 2, rect.bottom + offset, shadowPaint)
            }
            val bitmap = bitmap(index, rect)
            if (bitmap == null) {
                canvas.drawRect(rect, paint)
                continue
            }
            canvas.drawBitmap(bitmap, null, rect, paint)
        }
    }

    // A page at its size on screen, at most 2048 pixels wide (more zoom draws it scaled).
    private fun bitmap(index: Int, rect: RectF): Bitmap? {
        bitmaps.get(index)?.let { return it }
        val document = document ?: return null
        val width = min(rect.width().roundToInt(), 2048).coerceAtLeast(1)
        val height = (rect.height() * width / rect.width()).roundToInt().coerceAtLeast(1)
        val bitmap = try {
            document.withRenderer { renderer ->
                renderer.openPage(index).use { page ->
                    val made = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    made.eraseColor(Color.WHITE)
                    page.render(made, Rect(0, 0, width, height), null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    made
                }
            }
        } catch (error: Throwable) {
            null
        } ?: return null
        bitmaps.put(index, bitmap)
        return bitmap
    }

    //
    // Gestures
    //
    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {

        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            scrollBy(distanceX.roundToInt(), distanceY.roundToInt())
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            scroller.fling(scrollX, scrollY, -velocityX.roundToInt(), -velocityY.roundToInt(), 0, maxScrollX(), 0, maxScrollY())
            postInvalidateOnAnimation()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            zoom(to = if (zoom > minimumZoom) minimumZoom else min(2f, maximumZoom), focusX = e.x, focusY = e.y)
            return true
        }
    })

    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoom(to = zoom * detector.scaleFactor, focusX = detector.focusX, focusY = detector.focusY)
            return true
        }
    })

    private fun zoom(to: Float, focusX: Float, focusY: Float) {
        val next = to.coerceIn(minimumZoom, maximumZoom)
        if (next == zoom) {
            return
        }
        val ratio = next / zoom
        val contentX = scrollX + focusX
        val contentY = scrollY + focusY
        zoom = next
        scrollTo((contentX * ratio - focusX).roundToInt(), (contentY * ratio - focusY).roundToInt())
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        pinch.onTouchEvent(event)
        if (!pinch.isInProgress) {
            gestures.onTouchEvent(event)
        }
        return true
    }

    override fun scrollTo(x: Int, y: Int) {
        super.scrollTo(x.coerceIn(0, maxScrollX()), y.coerceIn(0, maxScrollY()))
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.currX, scroller.currY)
            postInvalidateOnAnimation()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        scrollTo(scrollX, scrollY)
    }
}
