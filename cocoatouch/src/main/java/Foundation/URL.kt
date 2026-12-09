package Foundation

import java.io.File


// A parsed address, immutable. Characters a URL cannot hold are percent-encoded as iOS 17 does.
class URL private constructor(val absoluteString: String) {

    private val parts: UrlParts = UrlParts.parse(absoluteString)

    companion object {

        private val unreserved = "!$&'()*+,;=:@/?#[]%-._~"

        operator fun invoke(string: String): URL? {
            if (string.isEmpty()) {
                return null
            }
            val encoded = encodeInvalid(string)
            if (!UrlParts.isValid(encoded)) {
                return null
            }
            return URL(encoded)
        }

        operator fun invoke(fileURLWithPath: String, isDirectory: Boolean = false): URL {
            val encoded = percentEncode(fileURLWithPath, "/-._~!$&'()*+,;=:@")
            val directoryMark = if (isDirectory && !encoded.endsWith("/")) "/" else ""
            return URL("file://" + (if (encoded.startsWith("/")) "" else "/") + encoded + directoryMark)
        }

        // Anything outside ASCII or not allowed in a URL becomes %XX; a % that starts a valid escape stays.
        private fun encodeInvalid(string: String): String {
            val result = StringBuilder(string.length)
            var index = 0
            while (index < string.length) {
                val character = string[index]
                val isEscape = character == '%' && index + 2 < string.length + 0 && isHex(string[index + 1]) && isHex(string[index + 2])
                if (character.code < 128 && (character.isLetterOrDigit() || unreserved.indexOf(character) >= 0 && (character != '%' || isEscape))) {
                    result.append(character)
                    index += 1
                    continue
                }
                val scalar = string.codePointAt(index)
                result.append(percentEncode(kotlin.text.String(java.lang.Character.toChars(scalar)), ""))
                index += java.lang.Character.charCount(scalar)
            }
            return result.toString()
        }

        private fun isHex(character: Char): Boolean {
            return character in '0'..'9' || character in 'a'..'f' || character in 'A'..'F'
        }

        internal fun percentEncode(text: String, allowed: String): String {
            val result = StringBuilder(text.length)
            for (byte in text.toByteArray(Charsets.UTF_8)) {
                val value = byte.toInt() and 0xFF
                val character = value.toChar()
                if (value < 128 && (character.isLetterOrDigit() || allowed.indexOf(character) >= 0)) {
                    result.append(character)
                    continue
                }
                result.append('%').append("0123456789ABCDEF"[value shr 4]).append("0123456789ABCDEF"[value and 15])
            }
            return result.toString()
        }

        internal fun percentDecode(text: String): String {
            if (text.indexOf('%') < 0) {
                return text
            }
            val bytes = java.io.ByteArrayOutputStream()
            var index = 0
            while (index < text.length) {
                val character = text[index]
                if (character == '%' && index + 2 < text.length + 0 && isHex(text[index + 1]) && isHex(text[index + 2])) {
                    bytes.write(text.substring(index + 1, index + 3).toInt(16))
                    index += 3
                    continue
                }
                bytes.write(character.toString().toByteArray(Charsets.UTF_8))
                index += 1
            }
            return kotlin.text.String(bytes.toByteArray(), Charsets.UTF_8)
        }
    }

    val scheme: String?
        get() {
            return parts.scheme
        }

    val host: String?
        get() {
            return parts.host
        }

    val port: Int?
        get() {
            return parts.port
        }

    val user: String?
        get() {
            return parts.user
        }

    // Percent-decoded.
    val path: String
        get() {
            // Foundation's path drops a directory's trailing slash (but keeps the root "/").
            val decoded = percentDecode(parts.path)
            if (decoded.length > 1 && decoded.endsWith("/")) {
                return decoded.dropLast(1)
            }
            return decoded
        }

    val query: String?
        get() {
            return parts.query?.let { percentDecode(it) }
        }

    val fragment: String?
        get() {
            return parts.fragment?.let { percentDecode(it) }
        }

    val isFileURL: Boolean
        get() {
            return parts.scheme == "file"
        }

    val pathComponents: List<String>
        get() {
            val names = parts.path.split('/').filter { it.isNotEmpty() }.map { percentDecode(it) }
            return if (parts.path.startsWith("/")) listOf("/") + names else names
        }

    val lastPathComponent: String
        get() {
            val trimmed = path.trimEnd('/')
            if (trimmed.isEmpty()) {
                return if (path.isEmpty()) "" else "/"
            }
            return trimmed.substringAfterLast('/')
        }

    val pathExtension: String
        get() {
            val name = lastPathComponent
            val dot = name.lastIndexOf('.')
            return if (dot <= 0) "" else name.substring(dot + 1)
        }

    val standardizedFileURL: URL
        get() {
            if (!isFileURL) {
                return this
            }
            return URL(fileURLWithPath = File(path).toPath().normalize().toString(), isDirectory = path.endsWith("/"))
        }

    fun appendingPathComponent(pathComponent: String, isDirectory: Boolean = false): URL {
        val encoded = percentEncode(pathComponent, "/-._~!$&'()*+,;=:@")
        val base = parts.withPath(parts.path.trimEnd('/') + "/" + encoded + (if (isDirectory) "/" else ""))
        return URL(base)
    }

    fun deletingLastPathComponent(): URL {
        val trimmed = parts.path.trimEnd('/')
        val slash = trimmed.lastIndexOf('/')
        val parent = if (slash < 0) "" else trimmed.substring(0, slash + 1)
        return URL(parts.withPath(parent))
    }

    fun deletingPathExtension(): URL {
        val trimmed = parts.path.trimEnd('/')
        val dot = trimmed.lastIndexOf('.')
        if (dot <= trimmed.lastIndexOf('/') + 1) {
            return this
        }
        return URL(parts.withPath(trimmed.substring(0, dot)))
    }

    override fun equals(other: Any?): Boolean {
        return other is URL && other.absoluteString == absoluteString
    }

    override fun hashCode(): Int {
        return absoluteString.hashCode()
    }

    override fun toString(): String {
        return absoluteString
    }
}


// RFC 3986 split: scheme://user@host:port/path?query#fragment, each kept as written.
internal class UrlParts(
    val scheme: String?,
    val authority: String?,
    val path: String,
    val query: String?,
    val fragment: String?
) {

    companion object {

        private val grammar = Regex("^(?:([^:/?#]+):)?(?://([^/?#]*))?([^?#]*)(?:\\?([^#]*))?(?:#(.*))?$", RegexOption.DOT_MATCHES_ALL)
        private val schemeGrammar = Regex("^[A-Za-z][A-Za-z0-9+.-]*$")

        fun isValid(text: String): Boolean {
            val match = grammar.matchEntire(text) ?: return false
            val scheme = match.groups[1]?.value
            return scheme == null || schemeGrammar.matches(scheme)
        }

        fun parse(text: String): UrlParts {
            val match = grammar.matchEntire(text)!!
            return UrlParts(
                scheme = match.groups[1]?.value,
                authority = match.groups[2]?.value,
                path = match.groups[3]!!.value,
                query = match.groups[4]?.value,
                fragment = match.groups[5]?.value
            )
        }
    }

    private val hostAndPort: String?
        get() {
            return authority?.substringAfterLast('@')
        }

    val host: String?
        get() {
            val value = hostAndPort ?: return null
            val host = if (value.startsWith("[")) value.substringBefore(']') + "]" else value.substringBefore(':')
            return if (host.isEmpty()) null else host.removePrefix("[").removeSuffix("]")
        }

    val port: Int?
        get() {
            val value = hostAndPort ?: return null
            if (value.startsWith("[") && !value.contains("]:")) {
                return null
            }
            return value.substringAfterLast(':', "").toIntOrNull()
        }

    val user: String?
        get() {
            val value = authority ?: return null
            return if (value.contains('@')) value.substringBefore('@').substringBefore(':') else null
        }

    fun withPath(newPath: String): String {
        val builder = StringBuilder()
        if (scheme != null) {
            builder.append(scheme).append(':')
        }
        if (authority != null) {
            builder.append("//").append(authority)
        }
        builder.append(newPath)
        if (query != null) {
            builder.append('?').append(query)
        }
        if (fragment != null) {
            builder.append('#').append(fragment)
        }
        return builder.toString()
    }
}
