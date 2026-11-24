package UIKit

import Foundation.*


// Swift's AttributeContainer, a value: `AttributeContainer()`, `AttributeContainer(mapOf(Key.font to f))`.
// One read from a property (`runs.first?.attributes`) is a copy of its own.
class AttributeContainer {

    internal val values: LinkedHashMap<NSAttributedString.Key, Any>

    // Set on a copy handed out by a property of a value: a change is written back there.
    internal var writeBack: ((AttributeContainer) -> Unit)? = null

    constructor() {
        values = LinkedHashMap()
    }

    constructor(dictionary: Map<NSAttributedString.Key, Any?>) {
        values = LinkedHashMap(NSAttributedString.cleaned(dictionary))
    }

    internal constructor(values: Map<NSAttributedString.Key, Any>, unused: Unit) {
        this.values = LinkedHashMap(values)
    }

    val uiKit: AttributeScopes.UIKitAttributes
        get() {
            return AttributeScopes.UIKitAttributes(read = { values[it] }, write = { key, value -> set(key, value) })
        }

    var font: UIFont?
        get() {
            return uiKit.font
        }
        set(value) {
            uiKit.font = value
        }

    var foregroundColor: UIColor?
        get() {
            return uiKit.foregroundColor
        }
        set(value) {
            uiKit.foregroundColor = value
        }

    var backgroundColor: UIColor?
        get() {
            return uiKit.backgroundColor
        }
        set(value) {
            uiKit.backgroundColor = value
        }

    var underlineStyle: NSUnderlineStyle?
        get() {
            return uiKit.underlineStyle
        }
        set(value) {
            uiKit.underlineStyle = value
        }

    // Swift's `merge(_:mergePolicy:)` with the default policy: the other's values win.
    fun merge(other: AttributeContainer) {
        values.putAll(other.values)
        writeBack?.invoke(this)
    }

    fun merging(other: AttributeContainer): AttributeContainer {
        val result = copy()
        result.values.putAll(other.values)
        return result
    }

    fun copy(): AttributeContainer {
        return AttributeContainer(values, Unit)
    }

    override fun equals(other: Any?): Boolean {
        return other is AttributeContainer && other.values == values
    }

    override fun hashCode(): Int {
        return values.hashCode()
    }

    override fun toString(): String {
        return "AttributeContainer(${values})"
    }

    private fun set(key: NSAttributedString.Key, value: Any?) {
        if (value == null) {
            values.remove(key)
        } else {
            values[key] = value
        }
        writeBack?.invoke(this)
    }
}
