package UIKit

import Foundation.*
import UIKit.android.AssetCatalog
import UIKit.android.ImageSource
import UIKit.android.dataBytes
import UIKit.android.h
import UIKit.android.makeData
import UIKit.android.makeSize
import UIKit.android.w
import UIKit.android.x0
import UIKit.android.y0
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt


// An image: pixels from the asset catalog or data, or a vector (an SVG or PDF of the catalog, a
// symbol) drawn at whatever size it is shown. The same name gives the same object, as UIKit's
// cache does, so images compare as they do on iOS.
//
// For the authors of views that show images: `draw(canvas, dst, tintColor)` draws it in pixels;
// `isTemplate` says whether the view's tint colours it.
open class UIImage internal constructor(
    internal val source: ImageSource,
    val renderingMode: RenderingMode,
    internal val tint: UIColor?,
    val symbolConfiguration: SymbolConfiguration?,
    internal val symbolName: String?
) {

    val isSymbolImage: Boolean
        get() {
            return symbolName != null
        }

    val size: CGSize
        get() {
            val side = symbolSide()
            if (side != null) {
                return makeSize(side, side)
            }
            return makeSize(source.width, source.height)
        }

    val scale: CGFloat
        get() {
            val source = source
            if (source is ImageSource.Raster) {
                return source.scale
            }
            return UIScreen.main.scale
        }

    // The pixels of a bitmap image; null for one that is drawn (a symbol, a PDF, an SVG).
    val cgImage: CGImage?
        get() {
            val source = source
            if (source is ImageSource.Raster) {
                return CGImage(source.bitmap)
            }
            return null
        }

    // Drawn in the tint colour of the view showing it.
    internal val isTemplate: Boolean
        get() {
            if (tint != null) {
                return true
            }
            return renderingMode == RenderingMode.alwaysTemplate || (renderingMode == RenderingMode.automatic && isSymbolImage)
        }

    open fun withRenderingMode(renderingMode: RenderingMode): UIImage {
        return UIImage(source, renderingMode, tint, symbolConfiguration, symbolName)
    }

    open fun withTintColor(color: UIColor): UIImage {
        return UIImage(source, RenderingMode.alwaysOriginal, color, symbolConfiguration, symbolName)
    }

    open fun withTintColor(color: UIColor, renderingMode: RenderingMode): UIImage {
        return UIImage(source, renderingMode, color, symbolConfiguration, symbolName)
    }

    // An image here is drawn in its whole frame: it has no alignment insets to replace.
    open fun withAlignmentRectInsets(alignmentInsets: UIEdgeInsets): UIImage {
        return UIImage(source, renderingMode, tint, symbolConfiguration, symbolName)
    }

    open fun withConfiguration(configuration: Configuration): UIImage {
        val symbol = configuration as? SymbolConfiguration ?: return this
        return UIImage(source, renderingMode, tint, symbolConfiguration?.applying(symbol) ?: symbol, symbolName)
    }

    // Draws into dst, pixels of canvas. A template image takes tintColor (or its own from
    // withTintColor); an original one keeps its colours.
    fun draw(canvas: Canvas, dst: RectF, tintColor: UIColor?) {
        val own = tint
        val color = if (own != null) own else if (isTemplate) tintColor else null
        source.draw(canvas, dst, color?.cgColor?.argb())
    }

    // In the current graphics context (UIGraphicsImageRenderer), in points.
    open fun draw(`in`: CGRect) {
        val context = CGContext.current ?: return
        draw(context.canvas, RectF(`in`.x0.toFloat(), `in`.y0.toFloat(), (`in`.x0 + `in`.w).toFloat(), (`in`.y0 + `in`.h).toFloat()), null)
    }

    open fun draw(at: CGPoint) {
        val size = size
        draw(`in` = CGRect(x = at.x, y = at.y, width = size.width, height = size.height))
    }

    open fun pngData(): Data? {
        return encode(Bitmap.CompressFormat.PNG, 100)
    }

    open fun jpegData(compressionQuality: CGFloat): Data? {
        return encode(Bitmap.CompressFormat.JPEG, (compressionQuality.coerceIn(0.0, 1.0) * 100).roundToInt())
    }

    // The image's pixels: its own for a raster, the vector drawn at the screen's scale otherwise.
    internal fun bitmap(): Bitmap? {
        val source = source
        if (source is ImageSource.Raster && tint == null) {
            return source.bitmap
        }
        val size = size
        val scale = scale
        val width = max(ceil(size.width * scale).toInt(), 1)
        val height = max(ceil(size.height * scale).toInt(), 1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap), RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
        return bitmap
    }

    private fun encode(format: Bitmap.CompressFormat, quality: Int): Data? {
        val bitmap = bitmap() ?: return null
        val output = ByteArrayOutputStream()
        if (!bitmap.compress(format, quality, output)) {
            return null
        }
        return makeData(output.toByteArray())
    }

    // A symbol is square: its point size, scaled, plus the margin SF Symbols draw around the glyph.
    private fun symbolSide(): Double? {
        if (symbolName == null) {
            return null
        }
        val configuration = symbolConfiguration
        val pointSize = configuration?.pointSize?.takeIf { it > 0 } ?: SymbolConfiguration.defaultPointSize
        val factor = when (configuration?.scale) {
            SymbolConfiguration.Scale.small -> 0.8
            SymbolConfiguration.Scale.large -> 1.3
            else -> 1.0
        }
        return pointSize * factor * 1.2
    }

    enum class RenderingMode(val rawValue: Int) {
        automatic(0),
        alwaysOriginal(1),
        alwaysTemplate(2)
    }

    open class Configuration internal constructor()

    // A symbol's size: point size, weight (which the bundled outlines do not vary) and scale.
    class SymbolConfiguration(
        val pointSize: CGFloat,
        val weight: Weight = Weight.unspecified,
        val scale: Scale = Scale.unspecified
    ) : Configuration() {

        constructor(weight: Weight) : this(0.0, weight, Scale.unspecified)

        constructor(scale: Scale) : this(0.0, Weight.unspecified, scale)

        fun applying(configuration: SymbolConfiguration?): SymbolConfiguration {
            val other = configuration ?: return this
            return SymbolConfiguration(
                if (other.pointSize > 0) other.pointSize else pointSize,
                if (other.weight != Weight.unspecified) other.weight else weight,
                if (other.scale != Scale.unspecified) other.scale else scale
            )
        }

        override fun equals(other: Any?): Boolean {
            return other is SymbolConfiguration && other.pointSize == pointSize && other.weight == weight && other.scale == scale
        }

        override fun hashCode(): Int {
            return listOf(pointSize, weight, scale).hashCode()
        }

        enum class Weight {
            unspecified,
            ultraLight,
            thin,
            light,
            regular,
            medium,
            semibold,
            bold,
            heavy,
            black
        }

        enum class Scale {
            unspecified,
            default,
            small,
            medium,
            large
        }

        companion object {

            // UIKit's body text size, what a symbol is sized by without a configuration.
            const val defaultPointSize = 17.0

            val unspecified: SymbolConfiguration
                get() = SymbolConfiguration(0.0, Weight.unspecified, Scale.unspecified)
        }
    }

    companion object {

        private val named = HashMap<String, UIImage?>()
        private val symbols = HashMap<Pair<String, SymbolConfiguration?>, UIImage?>()

        // UIImage(cgImage:): the pixels at scale 1.
        operator fun invoke(cgImage: CGImage): UIImage {
            return from(cgImage.bitmap, 1.0)
        }

        // UIImage(): an empty image.
        operator fun invoke(): UIImage {
            return UIImage(ImageSource.Empty, RenderingMode.automatic, null, null, null)
        }

        // UIImage(named:) and UIImage(systemName:) differ only by label, which Kotlin cannot overload
        // on: one function, called with the label Swift writes.
        operator fun invoke(named: String? = null, systemName: String? = null): UIImage? {
            if (systemName != null) {
                return invoke(systemName = systemName, withConfiguration = null)
            }
            if (named == null) {
                return null
            }
            synchronized(this.named) {
                if (this.named.containsKey(named)) {
                    return this.named[named]
                }
                val image = loadNamed(named)
                this.named[named] = image
                return image
            }
        }

        // A symbol from the library's outlines (assets/cocoatouch/symbols/<name>.svg), or null.
        operator fun invoke(systemName: String, withConfiguration: Configuration?): UIImage? {
            val configuration = withConfiguration as? SymbolConfiguration
            val key = Pair(systemName, configuration)
            synchronized(symbols) {
                if (symbols.containsKey(key)) {
                    return symbols[key]
                }
                val source = loadSymbol(systemName)
                val image = source?.let { UIImage(it, RenderingMode.automatic, null, configuration, systemName) }
                symbols[key] = image
                return image
            }
        }

        // UIImage(data:): PNG, JPEG, GIF, WebP, HEIF (what Android decodes), at scale 1.
        operator fun invoke(data: Data): UIImage? {
            return invoke(data = data, scale = 1.0)
        }

        operator fun invoke(data: Data, scale: CGFloat): UIImage? {
            val source = ImageSource.decode(dataBytes(data), scale) ?: return null
            return UIImage(source, RenderingMode.automatic, null, null, null)
        }

        internal fun from(bitmap: Bitmap, scale: Double): UIImage {
            return UIImage(ImageSource.Raster(bitmap, scale), RenderingMode.automatic, null, null, null)
        }

        private fun loadNamed(name: String): UIImage? {
            // An app icon's name (Info.plist's CFBundleIconFiles) gives its picture, as on iOS.
            val folder = AssetCatalog.folder(name, "imageset") ?: AssetCatalog.folder(name, "appiconset") ?: return null
            val contents = AssetCatalog.contents(folder) ?: return null
            val images = contents.optJSONArray("images") ?: return null
            val screen = UIScreen.main.scale
            var best: Pair<String, Double>? = null
            for (index in 0 until images.length()) {
                val entry = images.optJSONObject(index) ?: continue
                val file = entry.optString("filename", "").takeIf { it.isNotEmpty() } ?: continue
                val idiom = entry.optString("idiom", "universal")
                if (idiom != "universal" && idiom != "iphone") {
                    continue
                }
                val scale = entry.optString("scale", "").removeSuffix("x").toDoubleOrNull() ?: 0.0
                best = better(best, Pair(file, scale), screen)
            }
            val chosen = best ?: return null
            val bytes = AssetCatalog.read("${folder}/${chosen.first}") ?: return null
            val extension = chosen.first.substringAfterLast('.').lowercase()
            val source = when (extension) {
                "svg" -> ImageSource.svg(bytes)
                "pdf" -> ImageSource.pdf(bytes)
                else -> ImageSource.decode(bytes, if (chosen.second > 0) chosen.second else scaleInName(chosen.first))
            } ?: return null
            val properties = contents.optJSONObject("properties")
            val mode = when (properties?.optString("template-rendering-intent")) {
                "template" -> RenderingMode.alwaysTemplate
                "original" -> RenderingMode.alwaysOriginal
                else -> RenderingMode.automatic
            }
            return UIImage(source, mode, null, null, null)
        }

        // A single-scale (vector) entry wins; otherwise the smallest scale at or above the
        // screen's, else the largest there is.
        private fun better(current: Pair<String, Double>?, candidate: Pair<String, Double>, screen: Double): Pair<String, Double> {
            if (current == null) {
                return candidate
            }
            if (current.second == 0.0) {
                return current
            }
            if (candidate.second == 0.0) {
                return candidate
            }
            val currentFits = current.second >= screen
            val candidateFits = candidate.second >= screen
            if (currentFits != candidateFits) {
                return if (candidateFits) candidate else current
            }
            if (currentFits) {
                return if (abs(candidate.second - screen) < abs(current.second - screen)) candidate else current
            }
            return if (candidate.second > current.second) candidate else current
        }

        private fun scaleInName(file: String): Double {
            val match = Regex("@(\\d)x\\.").find(file) ?: return 1.0
            return match.groupValues[1].toDouble()
        }

        private fun loadSymbol(name: String): ImageSource? {
            val path = "cocoatouch/symbols/${name}.svg"
            val bytes = readLibraryAsset(path) ?: return null
            val svg = ImageSource.svg(bytes) ?: return null
            return svg
        }

        private fun readLibraryAsset(path: String): ByteArray? {
            if (AndroidRuntime.isConfigured) {
                val bytes = runCatching { AndroidRuntime.context.assets.open(path).use { it.readBytes() } }.getOrNull()
                if (bytes != null) {
                    return bytes
                }
            }
            val stream = UIImage::class.java.classLoader?.getResourceAsStream("assets/${path}") ?: return null
            return stream.use { it.readBytes() }
        }
    }
}
