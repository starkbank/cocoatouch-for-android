package UIKit.android

import UIKit.UINib
import UIKit.UIView


// The registrations and reuse pools of a table or collection view: a cell that scrolls away waits
// here, by reuse identifier, for the next dequeue.
internal class ReuseQueue<Cell : UIView>(
    private val cellType: Class<Cell>,
    // Builds a registered class the way its view's init(style:reuseIdentifier:) / init(frame:) would.
    private val construct: (Class<out Cell>, String) -> Cell
) {

    private val nibs = HashMap<String, UINib>()
    private val classes = HashMap<String, Class<out Cell>>()
    private val pools = HashMap<String, ArrayDeque<Cell>>()

    // A nil nib or class removes the registration, as on iOS; the latest registration wins.
    fun register(nib: UINib?, identifier: String) {
        classes.remove(identifier)
        if (nib == null) {
            nibs.remove(identifier)
            return
        }
        nibs[identifier] = nib
    }

    fun register(type: Class<*>?, identifier: String) {
        nibs.remove(identifier)
        if (type == null) {
            classes.remove(identifier)
            return
        }
        if (!cellType.isAssignableFrom(type)) {
            throw IllegalArgumentException("${type.name} registered for '${identifier}' is not a ${cellType.simpleName}")
        }
        @Suppress("UNCHECKED_CAST")
        classes[identifier] = type as Class<out Cell>
    }

    fun isRegistered(identifier: String): Boolean {
        return nibs.containsKey(identifier) || classes.containsKey(identifier)
    }

    // A waiting cell, or null when none waits.
    fun dequeue(identifier: String): Cell? {
        return pools[identifier]?.removeLastOrNull()
    }

    fun enqueue(cell: Cell, identifier: String) {
        pools.getOrPut(identifier) { ArrayDeque() }.addLast(cell)
    }

    // A new cell from the registration, or null when nothing is registered under the identifier.
    fun make(identifier: String): Cell? {
        val nib = nibs[identifier]
        if (nib != null) {
            val objects = nib.instantiate(withOwner = null)
            val cell = objects.firstOrNull { cellType.isInstance(it) }
                ?: throw IllegalStateException("The nib registered for '${identifier}' has no ${cellType.simpleName} at its top level")
            return cellType.cast(cell)
        }
        val type = classes[identifier] ?: return null
        return construct(type, identifier)
    }
}
