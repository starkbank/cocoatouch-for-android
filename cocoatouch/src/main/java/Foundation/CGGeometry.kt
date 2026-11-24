package Foundation


// CoreGraphics value types. They are mutable classes with value equality, as Swift's vars are
// (`rect.origin.x = 1`); a Kotlin object is shared where a Swift struct is copied, so call `copy()`
// where the Swift relies on the copy (it returns an unbound copy).
//
// `onChange` is the write-through hook for UIKit: a view's `frame` getter hands out a copy with
// `onChange` set to a block that writes it back, so `view.frame.origin.y = 3` works as in Swift.
// It fires after any field changes, and a CGRect's hook also fires when its origin or size changes.

class CGPoint(x: CGFloat = 0.0, y: CGFloat = 0.0) {

    @JvmField
    var onChange: (() -> Unit)? = null

    var x: CGFloat = x
        set(value) {
            field = value
            onChange?.invoke()
        }

    var y: CGFloat = y
        set(value) {
            field = value
            onChange?.invoke()
        }

    companion object {
        val zero: CGPoint
            get() {
                return CGPoint(0.0, 0.0)
            }
    }

    fun copy(x: CGFloat = this.x, y: CGFloat = this.y): CGPoint {
        return CGPoint(x, y)
    }

    fun applying(t: CGAffineTransform): CGPoint {
        return CGPoint(x = t.a * x + t.c * y + t.tx, y = t.b * x + t.d * y + t.ty)
    }

    operator fun component1(): CGFloat {
        return x
    }

    operator fun component2(): CGFloat {
        return y
    }

    override fun equals(other: Any?): Boolean {
        return other is CGPoint && other.x == x && other.y == y
    }

    override fun hashCode(): Int {
        return 31 * x.hashCode() + y.hashCode()
    }

    override fun toString(): String {
        return "CGPoint(x=$x, y=$y)"
    }
}

class CGSize(width: CGFloat = 0.0, height: CGFloat = 0.0) {

    @JvmField
    var onChange: (() -> Unit)? = null

    var width: CGFloat = width
        set(value) {
            field = value
            onChange?.invoke()
        }

    var height: CGFloat = height
        set(value) {
            field = value
            onChange?.invoke()
        }

    companion object {
        val zero: CGSize
            get() {
                return CGSize(0.0, 0.0)
            }
    }

    fun copy(width: CGFloat = this.width, height: CGFloat = this.height): CGSize {
        return CGSize(width, height)
    }

    fun applying(t: CGAffineTransform): CGSize {
        return CGSize(width = Math.abs(t.a * width + t.c * height), height = Math.abs(t.b * width + t.d * height))
    }

    operator fun component1(): CGFloat {
        return width
    }

    operator fun component2(): CGFloat {
        return height
    }

    override fun equals(other: Any?): Boolean {
        return other is CGSize && other.width == width && other.height == height
    }

    override fun hashCode(): Int {
        return 31 * width.hashCode() + height.hashCode()
    }

    override fun toString(): String {
        return "CGSize(width=$width, height=$height)"
    }
}

class CGRect(origin: CGPoint, size: CGSize) {

    constructor(x: CGFloat, y: CGFloat, width: CGFloat, height: CGFloat) : this(CGPoint(x, y), CGSize(width, height))

    @JvmField
    var onChange: (() -> Unit)? = null

    // Assigning stores a copy, as Swift copies a struct; the stored one reports its changes to the rect.
    var origin: CGPoint = bind(origin.copy())
        set(value) {
            field = bind(value.copy())
            onChange?.invoke()
        }

    var size: CGSize = bind(size.copy())
        set(value) {
            field = bind(value.copy())
            onChange?.invoke()
        }

    private fun bind(point: CGPoint): CGPoint {
        point.onChange = { onChange?.invoke() }
        return point
    }

    private fun bind(size: CGSize): CGSize {
        size.onChange = { onChange?.invoke() }
        return size
    }

    companion object {
        val zero: CGRect
            get() {
                return CGRect(0.0, 0.0, 0.0, 0.0)
            }

        // The rectangle that is nothing: the identity of `union`.
        val `null`: CGRect
            get() {
                return CGRect(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 0.0, 0.0)
            }

        val infinite: CGRect
            get() {
                return CGRect(-Double.MAX_VALUE / 2, -Double.MAX_VALUE / 2, Double.MAX_VALUE, Double.MAX_VALUE)
            }
    }

    val width: CGFloat
        get() {
            return Math.abs(size.width)
        }

    val height: CGFloat
        get() {
            return Math.abs(size.height)
        }

    val minX: CGFloat
        get() {
            return Math.min(origin.x, origin.x + size.width)
        }

    val midX: CGFloat
        get() {
            return minX + width / 2
        }

    val maxX: CGFloat
        get() {
            return Math.max(origin.x, origin.x + size.width)
        }

    val minY: CGFloat
        get() {
            return Math.min(origin.y, origin.y + size.height)
        }

    val midY: CGFloat
        get() {
            return minY + height / 2
        }

    val maxY: CGFloat
        get() {
            return Math.max(origin.y, origin.y + size.height)
        }

    val isNull: Boolean
        get() {
            return origin.x.isInfinite() && origin.x > 0
        }

    val isInfinite: Boolean
        get() {
            return this == infinite
        }

    val isEmpty: Boolean
        get() {
            return isNull || width == 0.0 || height == 0.0
        }

    val standardized: CGRect
        get() {
            return CGRect(minX, minY, width, height)
        }

    val integral: CGRect
        get() {
            val box = standardized
            val x = Math.floor(box.minX)
            val y = Math.floor(box.minY)
            return CGRect(x, y, Math.ceil(box.maxX) - x, Math.ceil(box.maxY) - y)
        }

    fun insetBy(dx: CGFloat, dy: CGFloat): CGRect {
        val box = standardized
        if (box.width <= 2 * dx || box.height <= 2 * dy) {
            return CGRect.`null`
        }
        return CGRect(box.minX + dx, box.minY + dy, box.width - 2 * dx, box.height - 2 * dy)
    }

    fun offsetBy(dx: CGFloat, dy: CGFloat): CGRect {
        if (isNull) {
            return this
        }
        return CGRect(origin.x + dx, origin.y + dy, size.width, size.height)
    }

    // The edges are inside on the min side and outside on the max side, as CoreGraphics.
    fun contains(point: CGPoint): Boolean {
        return point.x >= minX && point.x < maxX && point.y >= minY && point.y < maxY
    }

    fun contains(rect: CGRect): Boolean {
        return union(rect) == this.standardized
    }

    fun intersects(rect: CGRect): Boolean {
        return !intersection(rect).isNull
    }

    fun intersection(rect: CGRect): CGRect {
        if (isNull || rect.isNull) {
            return CGRect.`null`
        }
        val left = Math.max(minX, rect.minX)
        val right = Math.min(maxX, rect.maxX)
        val top = Math.max(minY, rect.minY)
        val bottom = Math.min(maxY, rect.maxY)
        if (left > right || top > bottom) {
            return CGRect.`null`
        }
        return CGRect(left, top, right - left, bottom - top)
    }

    fun union(rect: CGRect): CGRect {
        if (isNull) {
            return rect.standardized
        }
        if (rect.isNull) {
            return standardized
        }
        val left = Math.min(minX, rect.minX)
        val right = Math.max(maxX, rect.maxX)
        val top = Math.min(minY, rect.minY)
        val bottom = Math.max(maxY, rect.maxY)
        return CGRect(left, top, right - left, bottom - top)
    }

    fun applying(t: CGAffineTransform): CGRect {
        val corners = listOf(CGPoint(minX, minY), CGPoint(maxX, minY), CGPoint(minX, maxY), CGPoint(maxX, maxY)).map { it.applying(t) }
        val left = corners.minOf { it.x }
        val top = corners.minOf { it.y }
        return CGRect(left, top, corners.maxOf { it.x } - left, corners.maxOf { it.y } - top)
    }

    // An unbound copy.
    fun copy(): CGRect {
        return CGRect(origin.copy(), size.copy())
    }

    override fun equals(other: Any?): Boolean {
        return other is CGRect && other.origin == origin && other.size == size
    }

    override fun hashCode(): Int {
        return 31 * origin.hashCode() + size.hashCode()
    }

    override fun toString(): String {
        return "CGRect(origin=$origin, size=$size)"
    }
}

data class CGAffineTransform(
    val a: CGFloat = 1.0,
    val b: CGFloat = 0.0,
    val c: CGFloat = 0.0,
    val d: CGFloat = 1.0,
    val tx: CGFloat = 0.0,
    val ty: CGFloat = 0.0
) {

    companion object {

        val identity: CGAffineTransform
            get() {
                return CGAffineTransform()
            }

        operator fun invoke(scaleX: CGFloat, y: CGFloat): CGAffineTransform {
            return CGAffineTransform(a = scaleX, d = y)
        }

        // The Unit keeps this apart from `invoke(scaleX, y)`: Kotlin tells overloads by types, not names.
        operator fun invoke(translationX: CGFloat, y: CGFloat, unused: Unit = Unit): CGAffineTransform {
            return CGAffineTransform(tx = translationX, ty = y)
        }

        operator fun invoke(rotationAngle: CGFloat): CGAffineTransform {
            val cosine = Math.cos(rotationAngle)
            val sine = Math.sin(rotationAngle)
            return CGAffineTransform(a = cosine, b = sine, c = -sine, d = cosine)
        }
    }

    val isIdentity: Boolean
        get() {
            return this == identity
        }

    // `t1.concatenating(t2)` applies t1 first, then t2.
    fun concatenating(t2: CGAffineTransform): CGAffineTransform {
        return CGAffineTransform(
            a = a * t2.a + b * t2.c,
            b = a * t2.b + b * t2.d,
            c = c * t2.a + d * t2.c,
            d = c * t2.b + d * t2.d,
            tx = tx * t2.a + ty * t2.c + t2.tx,
            ty = tx * t2.b + ty * t2.d + t2.ty
        )
    }

    // The same transform when it cannot be inverted, as CoreGraphics.
    fun inverted(): CGAffineTransform {
        val determinant = a * d - b * c
        if (determinant == 0.0) {
            return this
        }
        return CGAffineTransform(
            a = d / determinant,
            b = -b / determinant,
            c = -c / determinant,
            d = a / determinant,
            tx = (c * ty - d * tx) / determinant,
            ty = (b * tx - a * ty) / determinant
        )
    }

    fun translatedBy(x: CGFloat, y: CGFloat): CGAffineTransform {
        return CGAffineTransform(translationX = x, y = y).concatenating(this)
    }

    fun scaledBy(x: CGFloat, y: CGFloat): CGAffineTransform {
        return CGAffineTransform(scaleX = x, y = y).concatenating(this)
    }

    fun rotated(by: CGFloat): CGAffineTransform {
        return CGAffineTransform(rotationAngle = by).concatenating(this)
    }
}
