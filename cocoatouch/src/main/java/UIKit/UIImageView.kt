package UIKit

import Foundation.*
import UIKit.android.UIImageViewContent
import UIKit.android.makeSize
import android.graphics.RectF


// UIKit's image view over an Android view that draws the image where its contentMode puts it. A
// template image (a symbol, or one rendered alwaysTemplate) takes the view's tintColor. As on iOS
// it does not clip what scaleAspectFill or center lets overflow unless clipsToBounds is set.
open class UIImageView : UIView {

    private lateinit var content: UIImageViewContent

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor() : this(frame = CGRect.zero)

    constructor(image: UIImage?) : this(frame = CGRect(origin = CGPoint.zero, size = image?.size ?: CGSize.zero)) {
        this.image = image
    }

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    private fun setUp() {
        isUserInteractionEnabled = false
        content = UIImageViewContent(widget.context, this)
        widget.installNativeView(content)
    }

    open var image: UIImage? = null
        set(value) {
            if (value === field) {
                return
            }
            field = value
            imageDidChange()
        }

    // Applied to a symbol image when it is shown: its size and weight.
    open var preferredSymbolConfiguration: UIImage.SymbolConfiguration? = null
        set(value) {
            field = value
            imageDidChange()
        }

    override var contentMode: UIView.ContentMode
        get() {
            return super.contentMode
        }
        set(value) {
            super.contentMode = value
            content.invalidate()
        }

    override val intrinsicContentSize: CGSize
        get() {
            val shown = shownImage() ?: return makeSize(UIView.noIntrinsicMetric, UIView.noIntrinsicMetric)
            return shown.size
        }

    override fun sizeThatFits(size: CGSize): CGSize {
        return shownImage()?.size ?: bounds.size
    }

    override fun tintColorDidChange() {
        super.tintColorDidChange()
        content.invalidate()
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        content.invalidate()
    }

    // The image as drawn: with the preferred symbol configuration when it is a symbol.
    internal fun shownImage(): UIImage? {
        val image = image ?: return null
        val configuration = preferredSymbolConfiguration
        if (configuration == null || !image.isSymbolImage) {
            return image
        }
        return image.withConfiguration(configuration)
    }

    // Where the image goes in a view of width x height pixels, by contentMode.
    internal fun imageRect(width: Float, height: Float, scale: Double): RectF? {
        val shown = shownImage() ?: return null
        val imageWidth = (shown.size.width * scale).toFloat()
        val imageHeight = (shown.size.height * scale).toFloat()
        if (imageWidth <= 0f || imageHeight <= 0f) {
            return null
        }
        return when (contentMode) {
            UIView.ContentMode.scaleAspectFit -> fitted(width, height, imageWidth, imageHeight, minOf(width / imageWidth, height / imageHeight))
            UIView.ContentMode.scaleAspectFill -> fitted(width, height, imageWidth, imageHeight, maxOf(width / imageWidth, height / imageHeight))
            UIView.ContentMode.scaleToFill, UIView.ContentMode.redraw -> RectF(0f, 0f, width, height)
            else -> placed(width, height, imageWidth, imageHeight)
        }
    }

    private fun fitted(width: Float, height: Float, imageWidth: Float, imageHeight: Float, factor: Float): RectF {
        val shownWidth = imageWidth * factor
        val shownHeight = imageHeight * factor
        val left = (width - shownWidth) / 2
        val top = (height - shownHeight) / 2
        return RectF(left, top, left + shownWidth, top + shownHeight)
    }

    // The image at its own size, against the side or corner the mode names.
    private fun placed(width: Float, height: Float, imageWidth: Float, imageHeight: Float): RectF {
        val mode = contentMode
        val left = when (mode) {
            UIView.ContentMode.left, UIView.ContentMode.topLeft, UIView.ContentMode.bottomLeft -> 0f
            UIView.ContentMode.right, UIView.ContentMode.topRight, UIView.ContentMode.bottomRight -> width - imageWidth
            else -> (width - imageWidth) / 2
        }
        val top = when (mode) {
            UIView.ContentMode.top, UIView.ContentMode.topLeft, UIView.ContentMode.topRight -> 0f
            UIView.ContentMode.bottom, UIView.ContentMode.bottomLeft, UIView.ContentMode.bottomRight -> height - imageHeight
            else -> (height - imageHeight) / 2
        }
        return RectF(left, top, left + imageWidth, top + imageHeight)
    }

    private fun imageDidChange() {
        invalidateIntrinsicContentSize()
        content.invalidate()
    }
}
