package UIKit

import Foundation.*


// An action TalkBack offers in its actions menu.
class UIAccessibilityCustomAction {

    var name: String
    var actionHandler: ((UIAccessibilityCustomAction) -> Boolean)?
    private var target: Any? = null
    private var selector: Selector? = null

    constructor(name: String, actionHandler: (UIAccessibilityCustomAction) -> Boolean) {
        this.name = name
        this.actionHandler = actionHandler
    }

    constructor(name: String, target: Any?, selector: Selector) {
        this.name = name
        this.actionHandler = null
        this.target = target
        this.selector = selector
    }

    internal fun perform(): Boolean {
        val handler = actionHandler
        if (handler != null) {
            return handler(this)
        }
        val target = target ?: return false
        return selector?.send(to = target, argument = this) as? Boolean ?: true
    }
}
