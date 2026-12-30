package UIKit

import Foundation.*
import UIKit.android.TextRendering
import UIKit.android.makeData
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream


// Draws pages into a PDF; the block draws in points through its context (and UIColor.setFill(),
// UIImage.draw(in:), String.draw(at:withAttributes:)) after each beginPage().
open class UIGraphicsPDFRenderer(val bounds: CGRect) {

    open fun pdfData(actions: (UIGraphicsPDFRendererContext) -> Unit): Data {
        val document = PdfDocument()
        val context = UIGraphicsPDFRendererContext(document, bounds)
        try {
            // The placeholder is replaced by each page's context.
            // A page has its size in points whatever the phone: its text does not follow the
            // system's font size.
            TextRendering.withoutFontScale {
                CGContext.withCurrent(CGContext(Canvas())) {
                    actions(context)
                }
            }
            context.endPage()
            val output = ByteArrayOutputStream()
            document.writeTo(output)
            return makeData(output.toByteArray())
        } finally {
            document.close()
        }
    }
}


open class UIGraphicsPDFRendererContext internal constructor(
    private val document: PdfDocument,
    private val bounds: CGRect
) {

    private var page: PdfDocument.Page? = null
    private var pageCount = 0

    var cgContext: CGContext = CGContext(Canvas())
        private set

    open fun beginPage() {
        endPage()
        pageCount += 1
        val info = PdfDocument.PageInfo.Builder(bounds.width.toInt(), bounds.height.toInt(), pageCount).create()
        val started = document.startPage(info)
        page = started
        cgContext = CGContext(started.canvas)
        CGContext.replaceCurrent(cgContext)
    }

    internal fun endPage() {
        val finished = page ?: return
        document.finishPage(finished)
        page = null
    }
}
