package UniformTypeIdentifiers


// A type of file by its identifier, with the MIME type and the extensions the app deals with.
class UTType private constructor(val identifier: String, val preferredMIMEType: String?, private val extensions: List<String>) {

    companion object {

        val pdf = UTType("com.adobe.pdf", "application/pdf", listOf("pdf"))
        val jpeg = UTType("public.jpeg", "image/jpeg", listOf("jpg", "jpeg"))
        val png = UTType("public.png", "image/png", listOf("png"))
        val gif = UTType("com.compuserve.gif", "image/gif", listOf("gif"))
        val heic = UTType("public.heic", "image/heic", listOf("heic"))
        val plainText = UTType("public.plain-text", "text/plain", listOf("txt"))
        val utf8PlainText = UTType("public.utf8-plain-text", "text/plain", listOf())
        val json = UTType("public.json", "application/json", listOf("json"))
        val html = UTType("public.html", "text/html", listOf("html", "htm"))

        private val known = listOf(pdf, jpeg, png, gif, heic, plainText, json, html)

        // nil for an extension that is not one of these.
        operator fun invoke(filenameExtension: String): UTType? {
            val extension = filenameExtension.lowercase()
            return known.firstOrNull { it.extensions.contains(extension) }
        }
    }

    override fun equals(other: Any?): Boolean {
        return other is UTType && other.identifier == identifier
    }

    override fun hashCode(): Int {
        return identifier.hashCode()
    }

    override fun toString(): String {
        return identifier
    }
}
