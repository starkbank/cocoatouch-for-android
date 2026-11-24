package UIKit.nib


// One element of a parsed xib: immutable, so a parsed document is cached and shared by every
// instantiation of the nib.
class NibElement(
    val tag: String,
    val attributes: Map<String, String>,
    val children: List<NibElement>,
    val text: String
) {

    val id: String?
        get() {
            return attributes["id"]
        }

    // The property of the parent this element decodes into ("frame", "backgroundColor", ...).
    val key: String?
        get() {
            return attributes["key"]
        }

    // How an error names the element: its tag, id and Interface Builder label.
    val description: String
        get() {
            val label = attributes["userLabel"]?.let { " (${it})" } ?: ""
            val identifier = id?.let { " id=\"${it}\"" } ?: ""
            return "<${tag}>${identifier}${label}"
        }

    operator fun get(name: String): String? {
        return attributes[name]
    }

    fun child(tag: String): NibElement? {
        return children.firstOrNull { it.tag == tag }
    }

    fun keyed(key: String): NibElement? {
        return children.firstOrNull { it.key == key }
    }

    fun children(tag: String): List<NibElement> {
        return children.filter { it.tag == tag }
    }
}
