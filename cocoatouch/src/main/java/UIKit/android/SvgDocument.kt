package UIKit.android

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Xml
import androidx.core.graphics.PathParser
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader


// The small SVG renderer the asset catalog and the symbols need: <svg> with a viewBox, <g>, <path>,
// <rect>, <circle>, <ellipse>, <line>, <polyline>, <polygon>; fill, stroke and their opacities,
// stroke width, caps and joins, fill-rule, transforms on groups and shapes. <defs> (and the clip
// paths in it, which only clip to the view box in these files) are skipped.
internal class SvgDocument private constructor(
    val width: Float,
    val height: Float,
    private val viewBox: RectF,
    private val stretches: Boolean,
    private val shapes: List<Shape>
) {

    private class Shape(
        val path: Path,
        val fill: Int?,
        val stroke: Int?,
        val strokeWidth: Float,
        val cap: Paint.Cap,
        val join: Paint.Join
    )

    private class Style(
        var fill: String? = "#000000",
        var stroke: String? = null,
        var strokeWidth: Float = 1f,
        var opacity: Float = 1f,
        var fillOpacity: Float = 1f,
        var strokeOpacity: Float = 1f,
        var cap: Paint.Cap = Paint.Cap.BUTT,
        var join: Paint.Join = Paint.Join.MITER,
        var evenOdd: Boolean = false,
        var matrix: Matrix = Matrix()
    ) {
        fun copy(): Style {
            return Style(fill, stroke, strokeWidth, opacity, fillOpacity, strokeOpacity, cap, join, evenOdd, Matrix(matrix))
        }
    }

    // Draws the document into dst (pixels of canvas). tint, when given, replaces every colour
    // and keeps its alpha: a template image.
    fun draw(canvas: Canvas, dst: RectF, tint: Int?) {
        val matrix = Matrix()
        val box = viewBox
        if (box.width() <= 0 || box.height() <= 0) {
            return
        }
        if (stretches) {
            matrix.setRectToRect(box, dst, Matrix.ScaleToFit.FILL)
        } else {
            matrix.setRectToRect(box, dst, Matrix.ScaleToFit.CENTER)
        }
        val factor = matrix.mapRadius(1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (shape in shapes) {
            val path = Path(shape.path)
            path.transform(matrix)
            val fill = shape.fill
            if (fill != null) {
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.FILL
                paint.color = tinted(fill, tint)
                canvas.drawPath(path, paint)
            }
            val stroke = shape.stroke
            if (stroke != null && shape.strokeWidth > 0) {
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.STROKE
                paint.color = tinted(stroke, tint)
                paint.strokeWidth = shape.strokeWidth * factor
                paint.strokeCap = shape.cap
                paint.strokeJoin = shape.join
                canvas.drawPath(path, paint)
            }
        }
    }

    private fun tinted(color: Int, tint: Int?): Int {
        if (tint == null) {
            return color
        }
        val alpha = Color.alpha(color) * Color.alpha(tint) / 255
        return Color.argb(alpha, Color.red(tint), Color.green(tint), Color.blue(tint))
    }

    companion object {

        fun parse(text: String): SvgDocument? {
            return runCatching { parseOrThrow(text) }.getOrNull()
        }

        private fun parseOrThrow(text: String): SvgDocument? {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(text))
            val shapes = ArrayList<Shape>()
            val styles = ArrayList<Style>()
            var width = 0f
            var height = 0f
            var viewBox: RectF? = null
            var stretches = false
            var skipDepth = 0
            while (true) {
                val type = parser.next()
                if (type == XmlPullParser.END_DOCUMENT) {
                    break
                }
                if (type == XmlPullParser.END_TAG) {
                    if (skipDepth > 0) {
                        skipDepth -= 1
                        continue
                    }
                    if (parser.name == "svg" || parser.name == "g") {
                        styles.removeLastOrNull()
                    }
                    continue
                }
                if (type != XmlPullParser.START_TAG) {
                    continue
                }
                if (skipDepth > 0 || parser.name == "defs" || parser.name == "clipPath" || parser.name == "mask") {
                    skipDepth += 1
                    continue
                }
                val parent = styles.lastOrNull() ?: Style()
                val style = parent.copy()
                apply(parser, style)
                when (parser.name) {
                    "svg" -> {
                        width = length(parser.getAttributeValue(null, "width")) ?: 0f
                        height = length(parser.getAttributeValue(null, "height")) ?: 0f
                        viewBox = parseViewBox(parser.getAttributeValue(null, "viewBox"))
                        stretches = parser.getAttributeValue(null, "preserveAspectRatio") == "none"
                        styles.add(style)
                    }
                    "g" -> styles.add(style)
                    else -> {
                        val path = shapePath(parser) ?: continue
                        path.fillType = if (style.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
                        path.transform(style.matrix)
                        shapes.add(
                            Shape(
                                path = path,
                                fill = color(style.fill, style.opacity * style.fillOpacity),
                                stroke = color(style.stroke, style.opacity * style.strokeOpacity),
                                strokeWidth = style.strokeWidth * style.matrix.mapRadius(1f),
                                cap = style.cap,
                                join = style.join
                            )
                        )
                    }
                }
            }
            val box = viewBox ?: RectF(0f, 0f, width, height)
            if (width <= 0f) {
                width = box.width()
            }
            if (height <= 0f) {
                height = box.height()
            }
            return SvgDocument(width, height, box, stretches, shapes)
        }

        private fun apply(parser: XmlPullParser, style: Style) {
            val attributes = HashMap<String, String>()
            for (index in 0 until parser.attributeCount) {
                attributes[parser.getAttributeName(index)] = parser.getAttributeValue(index)
            }
            attributes["style"]?.split(';')?.forEach { declaration ->
                val parts = declaration.split(':', limit = 2)
                if (parts.size == 2) {
                    attributes[parts[0].trim()] = parts[1].trim()
                }
            }
            attributes["fill"]?.let { style.fill = it }
            attributes["stroke"]?.let { style.stroke = it }
            attributes["stroke-width"]?.let { style.strokeWidth = length(it) ?: style.strokeWidth }
            attributes["opacity"]?.let { style.opacity *= it.toFloatOrNull() ?: 1f }
            attributes["fill-opacity"]?.let { style.fillOpacity = it.toFloatOrNull() ?: 1f }
            attributes["stroke-opacity"]?.let { style.strokeOpacity = it.toFloatOrNull() ?: 1f }
            attributes["fill-rule"]?.let { style.evenOdd = it == "evenodd" }
            attributes["stroke-linecap"]?.let {
                style.cap = when (it) {
                    "round" -> Paint.Cap.ROUND
                    "square" -> Paint.Cap.SQUARE
                    else -> Paint.Cap.BUTT
                }
            }
            attributes["stroke-linejoin"]?.let {
                style.join = when (it) {
                    "round" -> Paint.Join.ROUND
                    "bevel" -> Paint.Join.BEVEL
                    else -> Paint.Join.MITER
                }
            }
            attributes["transform"]?.let { style.matrix.preConcat(transform(it)) }
        }

        private fun shapePath(parser: XmlPullParser): Path? {
            fun number(name: String): Float {
                return length(parser.getAttributeValue(null, name)) ?: 0f
            }
            val path = Path()
            when (parser.name) {
                "path" -> {
                    val data = parser.getAttributeValue(null, "d") ?: return null
                    return runCatching { PathParser.createPathFromPathData(data) }.getOrNull()
                }
                "rect" -> {
                    val rect = RectF(number("x"), number("y"), number("x") + number("width"), number("y") + number("height"))
                    val rx = length(parser.getAttributeValue(null, "rx")) ?: length(parser.getAttributeValue(null, "ry")) ?: 0f
                    val ry = length(parser.getAttributeValue(null, "ry")) ?: rx
                    path.addRoundRect(rect, rx, ry, Path.Direction.CW)
                }
                "circle" -> path.addCircle(number("cx"), number("cy"), number("r"), Path.Direction.CW)
                "ellipse" -> path.addOval(
                    RectF(number("cx") - number("rx"), number("cy") - number("ry"), number("cx") + number("rx"), number("cy") + number("ry")),
                    Path.Direction.CW
                )
                "line" -> {
                    path.moveTo(number("x1"), number("y1"))
                    path.lineTo(number("x2"), number("y2"))
                }
                "polyline", "polygon" -> {
                    val values = numbers(parser.getAttributeValue(null, "points") ?: return null)
                    if (values.size < 2) {
                        return null
                    }
                    path.moveTo(values[0], values[1])
                    var index = 2
                    while (index + 1 < values.size) {
                        path.lineTo(values[index], values[index + 1])
                        index += 2
                    }
                    if (parser.name == "polygon") {
                        path.close()
                    }
                }
                else -> return null
            }
            return path
        }

        private fun color(value: String?, opacity: Float): Int? {
            val text = value?.trim() ?: return null
            if (text == "none" || text.startsWith("url(")) {
                return null
            }
            val base = when {
                text == "currentColor" -> Color.BLACK
                text.startsWith("#") && text.length == 4 -> {
                    val r = text[1].digitToInt(16)
                    val g = text[2].digitToInt(16)
                    val b = text[3].digitToInt(16)
                    Color.rgb(r * 17, g * 17, b * 17)
                }
                text.startsWith("#") -> runCatching { Color.parseColor(text) }.getOrDefault(Color.BLACK)
                text.startsWith("rgb") -> {
                    val parts = numbers(text.substringAfter('(').substringBefore(')'))
                    Color.rgb(parts.getOrElse(0) { 0f }.toInt(), parts.getOrElse(1) { 0f }.toInt(), parts.getOrElse(2) { 0f }.toInt())
                }
                else -> runCatching { Color.parseColor(text) }.getOrDefault(Color.BLACK)
            }
            val alpha = (Color.alpha(base) * opacity.coerceIn(0f, 1f)).toInt()
            return Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
        }

        private fun transform(text: String): Matrix {
            val matrix = Matrix()
            val regex = Regex("(matrix|translate|scale|rotate)\\s*\\(([^)]*)\\)")
            for (match in regex.findAll(text)) {
                val values = numbers(match.groupValues[2])
                val step = Matrix()
                when (match.groupValues[1]) {
                    "matrix" -> if (values.size == 6) {
                        step.setValues(floatArrayOf(values[0], values[2], values[4], values[1], values[3], values[5], 0f, 0f, 1f))
                    }
                    "translate" -> step.setTranslate(values.getOrElse(0) { 0f }, values.getOrElse(1) { 0f })
                    "scale" -> step.setScale(values.getOrElse(0) { 1f }, values.getOrElse(1) { values.getOrElse(0) { 1f } })
                    "rotate" -> step.setRotate(values.getOrElse(0) { 0f }, values.getOrElse(1) { 0f }, values.getOrElse(2) { 0f })
                }
                matrix.preConcat(step)
            }
            return matrix
        }

        private fun parseViewBox(text: String?): RectF? {
            val values = numbers(text ?: return null)
            if (values.size != 4) {
                return null
            }
            return RectF(values[0], values[1], values[0] + values[2], values[1] + values[3])
        }

        private fun numbers(text: String): List<Float> {
            return text.split(Regex("[\\s,]+")).mapNotNull { it.trim().toFloatOrNull() }
        }

        // A length in user units; "px" and "pt" suffixes are dropped, percentages are not lengths here.
        private fun length(text: String?): Float? {
            val value = text?.trim() ?: return null
            if (value.endsWith("%")) {
                return null
            }
            return value.removeSuffix("px").removeSuffix("pt").toFloatOrNull()
        }
    }
}
