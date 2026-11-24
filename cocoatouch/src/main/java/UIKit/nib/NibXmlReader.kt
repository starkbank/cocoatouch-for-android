package UIKit.nib


// A small XML reader for Interface Builder documents. Hand-written so the same code runs on Android
// and in JVM unit tests (android.jar's XmlPullParser is a stub there) and builds the immutable
// NibElement tree in one pass. It reads what xibs contain: the prolog, comments, elements,
// attributes, character and entity references, CDATA. A DOCTYPE is skipped, never interpreted.
object NibXmlReader {

    fun read(text: String, name: String): NibElement {
        val cursor = Cursor(text, name)
        cursor.skipMisc()
        val root = cursor.readElement()
        cursor.skipMisc()
        if (!cursor.atEnd) {
            cursor.fail("content after the root element")
        }
        return root
    }

    private class Cursor(private val text: String, private val name: String) {

        private var position = 0

        val atEnd: Boolean
            get() {
                return position >= text.length
            }

        // Whitespace, the XML declaration, processing instructions, comments and a DOCTYPE.
        fun skipMisc() {
            while (true) {
                skipWhitespace()
                if (startsWith("<?")) {
                    skipPast("?>")
                    continue
                }
                if (startsWith("<!--")) {
                    skipPast("-->")
                    continue
                }
                if (startsWith("<!DOCTYPE")) {
                    skipPast(">")
                    continue
                }
                return
            }
        }

        fun readElement(): NibElement {
            expect('<')
            val tag = readName()
            val attributes = readAttributes()
            if (startsWith("/>")) {
                position += 2
                return NibElement(tag, attributes, listOf(), "")
            }
            expect('>')
            val children = ArrayList<NibElement>()
            val content = StringBuilder()
            while (true) {
                if (atEnd) {
                    fail("<${tag}> is not closed")
                }
                if (startsWith("</")) {
                    position += 2
                    val closing = readName()
                    if (closing != tag) {
                        fail("</${closing}> closes <${tag}>")
                    }
                    skipWhitespace()
                    expect('>')
                    return NibElement(tag, attributes, children, content.toString())
                }
                if (startsWith("<!--")) {
                    skipPast("-->")
                    continue
                }
                if (startsWith("<![CDATA[")) {
                    val end = text.indexOf("]]>", position + 9)
                    if (end < 0) {
                        fail("CDATA is not closed")
                    }
                    content.append(text, position + 9, end)
                    position = end + 3
                    continue
                }
                if (startsWith("<?")) {
                    skipPast("?>")
                    continue
                }
                if (text[position] == '<') {
                    children.add(readElement())
                    continue
                }
                readText(content)
            }
        }

        private fun readAttributes(): Map<String, String> {
            val attributes = LinkedHashMap<String, String>()
            while (true) {
                skipWhitespace()
                if (atEnd) {
                    fail("tag is not closed")
                }
                val next = text[position]
                if (next == '>' || startsWith("/>")) {
                    return attributes
                }
                val attribute = readName()
                skipWhitespace()
                expect('=')
                skipWhitespace()
                if (attributes.containsKey(attribute)) {
                    fail("attribute ${attribute} is repeated")
                }
                attributes[attribute] = readQuoted()
            }
        }

        // Attribute value normalisation as XML defines it: literal whitespace becomes a space,
        // references are decoded (so "&#10;" stays a line break).
        private fun readQuoted(): String {
            if (atEnd) {
                fail("attribute value expected")
            }
            val quote = text[position]
            if (quote != '"' && quote != '\'') {
                fail("attribute value must be quoted")
            }
            position += 1
            val value = StringBuilder()
            while (true) {
                if (atEnd) {
                    fail("attribute value is not closed")
                }
                val character = text[position]
                if (character == quote) {
                    position += 1
                    return value.toString()
                }
                if (character == '&') {
                    value.append(readReference())
                    continue
                }
                if (character == '<') {
                    fail("'<' inside an attribute value")
                }
                value.append(if (character == '\n' || character == '\r' || character == '\t') ' ' else character)
                position += 1
            }
        }

        private fun readText(into: StringBuilder) {
            while (!atEnd && text[position] != '<') {
                if (text[position] == '&') {
                    into.append(readReference())
                    continue
                }
                into.append(text[position])
                position += 1
            }
        }

        private fun readReference(): String {
            val end = text.indexOf(';', position)
            if (end < 0 || end - position > 12) {
                fail("bad entity reference")
            }
            val entity = text.substring(position + 1, end)
            position = end + 1
            when (entity) {
                "lt" -> return "<"
                "gt" -> return ">"
                "amp" -> return "&"
                "quot" -> return "\""
                "apos" -> return "'"
            }
            val code = when {
                entity.startsWith("#x") -> entity.substring(2).toIntOrNull(16)
                entity.startsWith("#") -> entity.substring(1).toIntOrNull()
                else -> null
            }
            if (code == null || !Character.isValidCodePoint(code)) {
                fail("unknown entity &${entity};")
            }
            return String(Character.toChars(code))
        }

        private fun readName(): String {
            val start = position
            while (!atEnd && isNameCharacter(text[position])) {
                position += 1
            }
            if (position == start) {
                fail("name expected")
            }
            return text.substring(start, position)
        }

        private fun isNameCharacter(character: Char): Boolean {
            return character.isLetterOrDigit() || character == '_' || character == '-' || character == '.' || character == ':'
        }

        private fun skipWhitespace() {
            while (!atEnd && text[position].isWhitespace()) {
                position += 1
            }
        }

        private fun skipPast(terminator: String) {
            val end = text.indexOf(terminator, position)
            if (end < 0) {
                fail("${terminator} expected")
            }
            position = end + terminator.length
        }

        private fun startsWith(prefix: String): Boolean {
            return text.startsWith(prefix, position)
        }

        private fun expect(character: Char) {
            if (atEnd || text[position] != character) {
                fail("'${character}' expected")
            }
            position += 1
        }

        fun fail(reason: String): Nothing {
            val line = text.substring(0, minOf(position, text.length)).count { it == '\n' } + 1
            throw IllegalStateException("${name}: malformed XML at line ${line}: ${reason}")
        }
    }
}
