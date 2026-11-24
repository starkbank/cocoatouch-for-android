package PDFKit

import Foundation.*
import UIKit.UIColor
import UIKit.UIEdgeInsets
import UIKit.UIView


// Shows a document's pages one under the other, scrolling vertically, zoomed by a pinch or a double
// tap (PDFKit's single page continuous display). With autoScales the pages fit the view's width.
open class PDFView : UIView {

    private val pages = PDFPagesWidget(UIKit.UIApplication.shared.context)

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    // PDFKit's grey behind the pages, which the owner may change.
    private fun setUp() {
        widget.installNativeView(pages, isAccessible = true)
        backgroundColor = UIColor(red = 229.0 / 255.0, green = 229.0 / 255.0, blue = 234.0 / 255.0, alpha = 1.0)
        pageBreakMargins = UIEdgeInsets(top = 4.75, left = 4.0, bottom = 4.75, right = 4.0)
    }

    open var document: PDFDocument? = null
        set(value) {
            field = value
            pages.document = value
        }

    open var autoScales: Boolean = false
        set(value) {
            field = value
            pages.autoScales = value
        }

    open var minScaleFactor: CGFloat
        get() {
            return pages.minimumZoom.toDouble()
        }
        set(value) {
            pages.minimumZoom = value.toFloat()
        }

    open var maxScaleFactor: CGFloat
        get() {
            return pages.maximumZoom.toDouble()
        }
        set(value) {
            pages.maximumZoom = value.toFloat()
        }

    // The pages always scroll one under the other: singlePageContinuous, the only mode the app shows
    // (the others are kept for a caller to read back).
    open var displayMode: PDFDisplayMode = PDFDisplayMode.singlePageContinuous

    open var pageShadowsEnabled: Boolean = true
        set(value) {
            field = value
            pages.pageShadows = value
        }

    // Points around each page, PDFKit's default until set.
    open var pageBreakMargins: UIEdgeInsets = UIEdgeInsets()
        get() {
            return field.copy()
        }
        set(value) {
            field = value.copy()
            val scale = pages.resources.displayMetrics.density
            pages.margins = android.graphics.RectF((value.left * scale).toFloat(), (value.top * scale).toFloat(), (value.right * scale).toFloat(), (value.bottom * scale).toFloat())
        }
}


enum class PDFDisplayMode {
    singlePage,
    singlePageContinuous,
    twoUp,
    twoUpContinuous
}
