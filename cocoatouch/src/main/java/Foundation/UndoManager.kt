package Foundation


// An undo stack: each registered action undoes something, and while it runs, what it registers is
// the redo. Nothing in the app registers directly; UIKit's text views do.
class UndoManager {

    private val undoStack = ArrayList<() -> Unit>()
    private val redoStack = ArrayList<() -> Unit>()
    private var isUndoing = false
    private var isRedoing = false

    val canUndo: Boolean
        get() {
            return undoStack.isNotEmpty()
        }

    val canRedo: Boolean
        get() {
            return redoStack.isNotEmpty()
        }

    fun registerUndo(withTarget: Any, handler: (Any) -> Unit) {
        val action = { handler(withTarget) }
        if (isUndoing) {
            redoStack.add(action)
            return
        }
        undoStack.add(action)
        if (!isRedoing) {
            redoStack.clear()
        }
    }

    fun undo() {
        val action = undoStack.removeLastOrNull() ?: return
        isUndoing = true
        try {
            action()
        } finally {
            isUndoing = false
        }
    }

    fun redo() {
        val action = redoStack.removeLastOrNull() ?: return
        isRedoing = true
        try {
            action()
        } finally {
            isRedoing = false
        }
    }

    fun removeAllActions() {
        undoStack.clear()
        redoStack.clear()
    }
}
