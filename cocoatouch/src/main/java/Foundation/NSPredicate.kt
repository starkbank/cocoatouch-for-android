package Foundation


// `NSPredicate { evaluatedObject, bindings in ... }`: the block form only (format strings are not supported).
class NSPredicate(
    val block: (evaluatedObject: Any?, bindings: Map<String, Any?>?) -> Boolean
) {

    fun evaluate(with: Any?): Boolean {
        return block(with, null)
    }
}
