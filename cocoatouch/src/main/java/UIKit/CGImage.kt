package UIKit

import android.graphics.Bitmap


// A bitmap with no point size or scale of its own: what `CGContext.makeImage()` gives and
// `UIImage(cgImage:)` shows.
open class CGImage internal constructor(internal val bitmap: Bitmap) {

    val width: Int
        get() {
            return bitmap.width
        }

    val height: Int
        get() {
            return bitmap.height
        }
}


class CGColorSpace internal constructor(internal val isGray: Boolean = false)


fun CGColorSpaceCreateDeviceRGB(): CGColorSpace {
    return CGColorSpace()
}


fun CGColorSpaceCreateDeviceGray(): CGColorSpace {
    return CGColorSpace(isGray = true)
}


// The raw values of Apple's CGImageAlphaInfo, which `bitmapInfo` takes.
enum class CGImageAlphaInfo(val rawValue: Int) {
    none(0),
    premultipliedLast(1),
    premultipliedFirst(2),
    last(3),
    first(4),
    noneSkipLast(5),
    noneSkipFirst(6)
}
