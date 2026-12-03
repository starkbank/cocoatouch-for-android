package UIKit

import Foundation.*


// An item of a toolbar: a title or image with a target and action, a custom view, or a space
// (flexibleSpace shares out what the toolbar has left). A null target sends the action up the
// responder chain from the first responder, as UIKit's does.
open class UIBarButtonItem : NSObject {

    // A xib's system item: what the builder put in the coder under "systemItem" (its name or raw value).
    internal var systemItem: SystemItem? = null

    // The toolbar showing this item, told when the item changes.
    internal var toolbar: UIToolbar? = null

    constructor() : super()

    constructor(title: String?, style: Style, target: Any?, action: Selector?) : super() {
        this.title = title
        this.style = style
        this.target = target
        this.action = action
    }

    constructor(image: UIImage?, style: Style, target: Any?, action: Selector?) : super() {
        this.image = image
        this.style = style
        this.target = target
        this.action = action
    }

    constructor(barButtonSystemItem: SystemItem, target: Any?, action: Selector?) : super() {
        systemItem = barButtonSystemItem
        this.target = target
        this.action = action
        if (barButtonSystemItem == SystemItem.done) {
            style = Style.done
        }
    }

    constructor(customView: UIView) : super() {
        this.customView = customView
    }

    constructor(coder: NSCoder) : super() {
        systemItem = SystemItem.from(coder.decodeObject(forKey = "systemItem"))
        Style.from(coder.decodeObject(forKey = "style"))?.let { style = it }
    }

    open var title: String? = null
        set(value) {
            field = value
            changed()
        }

    open var image: UIImage? = null
        set(value) {
            field = value
            changed()
        }

    open var style: Style = Style.plain
        set(value) {
            field = value
            changed()
        }

    open var target: Any? = null

    open var action: Selector? = null

    open var isEnabled: Boolean = true
        set(value) {
            field = value
            changed()
        }

    open var tintColor: UIColor? = null
        set(value) {
            field = value
            changed()
        }

    open var width: CGFloat = 0.0
        set(value) {
            field = value
            changed()
        }

    open var customView: UIView? = null
        set(value) {
            field = value
            changed()
        }

    open var tag: Int = 0

    open var accessibilityLabel: String? = null
        set(value) {
            field = value
            changed()
        }

    internal val isFlexibleSpace: Boolean
        get() {
            return systemItem == SystemItem.flexibleSpace
        }

    internal val isFixedSpace: Boolean
        get() {
            return systemItem == SystemItem.fixedSpace
        }

    // Sends the action as a tap on the item does.
    internal fun perform() {
        val action = action ?: return
        val receiver = target ?: responderImplementing(action) ?: return
        action.send(to = receiver, argument = this)
    }

    private fun responderImplementing(action: Selector): Any? {
        var responder: UIResponder? = UIResponder.current ?: toolbar
        while (responder != null) {
            if (action.isImplemented(by = responder)) {
                return responder
            }
            responder = responder.next
        }
        return null
    }

    private fun changed() {
        toolbar?.itemsDidChange()
    }

    enum class Style(val rawValue: Int) {
        plain(0),
        bordered(1),
        done(2);

        companion object {

            operator fun invoke(rawValue: Int): Style? = entries.firstOrNull { it.rawValue == rawValue }

            internal fun from(coded: Any?): Style? {
                if (coded is Style) {
                    return coded
                }
                if (coded is Number) {
                    return invoke(rawValue = coded.toInt())
                }
                return entries.firstOrNull { it.name == coded }
            }
        }
    }

    enum class SystemItem(val rawValue: Int) {
        done(0),
        cancel(1),
        edit(2),
        save(3),
        add(4),
        flexibleSpace(5),
        fixedSpace(6),
        compose(7),
        reply(8),
        action(9),
        organize(10),
        bookmarks(11),
        search(12),
        refresh(13),
        stop(14),
        camera(15),
        trash(16),
        play(17),
        pause(18),
        rewind(19),
        fastForward(20),
        undo(21),
        redo(22),
        close(24);

        companion object {

            operator fun invoke(rawValue: Int): SystemItem? = entries.firstOrNull { it.rawValue == rawValue }

            internal fun from(coded: Any?): SystemItem? {
                if (coded is SystemItem) {
                    return coded
                }
                if (coded is Number) {
                    return invoke(rawValue = coded.toInt())
                }
                return entries.firstOrNull { it.name == coded }
            }
        }
    }

    companion object {

        fun flexibleSpace(): UIBarButtonItem {
            return UIBarButtonItem(barButtonSystemItem = SystemItem.flexibleSpace, target = null, action = null)
        }

        fun fixedSpace(width: CGFloat): UIBarButtonItem {
            val item = UIBarButtonItem(barButtonSystemItem = SystemItem.fixedSpace, target = null, action = null)
            item.width = width
            return item
        }
    }
}
