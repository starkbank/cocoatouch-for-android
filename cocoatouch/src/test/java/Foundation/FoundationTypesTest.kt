package Foundation

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File


class FoundationTypesTest {

    // URL

    @Test
    fun urlParsesItsParts() {
        val url = URL(string = "https://user@stark.starkbank.com:8443/reset/now.txt?info=abc%20d&x=1#top")!!
        assertEquals("https", url.scheme)
        assertEquals("stark.starkbank.com", url.host)
        assertEquals(8443, url.port)
        assertEquals("user", url.user)
        assertEquals("/reset/now.txt", url.path)
        assertEquals("info=abc d&x=1", url.query)
        assertEquals("top", url.fragment)
        assertEquals("now.txt", url.lastPathComponent)
        assertEquals("txt", url.pathExtension)
        assertEquals("https://user@stark.starkbank.com:8443/reset/now.txt?info=abc%20d&x=1#top", url.absoluteString)
    }

    @Test
    fun urlSplitsItsPathAsFoundationDoes() {
        assertEquals(listOf("/", "invite", "5012345678901234"), URL(string = "https://x.com/invite/5012345678901234#info=QUJD")!!.pathComponents)
        assertEquals(listOf<String>(), URL(string = "https://x.com")!!.pathComponents)
        assertEquals(listOf("/"), URL(string = "https://x.com/")!!.pathComponents)
        assertEquals(listOf("/", "a"), URL(string = "https://x.com/a/")!!.pathComponents)
        assertEquals(listOf("/", "a", "b"), URL(string = "https://x.com/a//b")!!.pathComponents)
        assertEquals(listOf("/", "a b", "c/d"), URL(string = "https://x.com/a%20b/c%2Fd")!!.pathComponents)
        assertEquals(listOf("a", "b"), URL(string = "a/b")!!.pathComponents)
        assertEquals(listOf<String>(), URL(string = "starkbank://challenge?x=1")!!.pathComponents)
        assertEquals(listOf("ana@x.com"), URL(string = "mailto:ana@x.com")!!.pathComponents)
    }

    @Test
    fun urlIsFailableAndEncodesWhatItMust() {
        assertNull(URL(string = ""))
        assertNull(URL(string = "1http://x"))
        assertEquals("https://x.com/a%20b", URL(string = "https://x.com/a b")!!.absoluteString)
        assertEquals("https://x.com/%C3%A9", URL(string = "https://x.com/é")!!.absoluteString)
        assertEquals("https://x.com/100%25", URL(string = "https://x.com/100%")!!.absoluteString)
        assertNull(URL(string = "message://")!!.host)
        assertEquals("message", URL(string = "message://")!!.scheme)
        assertEquals(URL(string = "https://a.com"), URL(string = "https://a.com"))
        assertNull(URL(string = "/relative/path")!!.scheme)
    }

    @Test
    fun fileUrlsAppendAndDelete() {
        val folder = URL(fileURLWithPath = "/tmp/receipts", isDirectory = true)
        assertTrue(folder.isFileURL)
        assertEquals("/tmp/receipts", folder.path)
        val file = folder.appendingPathComponent("My File.pdf")
        assertEquals("/tmp/receipts/My File.pdf", file.path)
        assertEquals("file:///tmp/receipts/My%20File.pdf", file.absoluteString)
        assertEquals("My File", file.deletingPathExtension().lastPathComponent)
        assertEquals("pdf", file.pathExtension)
        assertEquals("receipts", file.deletingLastPathComponent().lastPathComponent)
        assertEquals("", URL(fileURLWithPath = "archive").pathExtension)
        assertEquals("a", URL(fileURLWithPath = ".a").lastPathComponent.removePrefix("."))
        assertEquals("", URL(fileURLWithPath = ".hidden").pathExtension)
        assertEquals("/tmp/x", URL(fileURLWithPath = "/tmp/a/../x").standardizedFileURL.path)
    }

    @Test
    fun urlComponentsWriteTheQueryAsTheApiExpects() {
        val components = URLComponents(string = "https://api.starkbank.com/v2/x")!!
        components.queryItems = mapOf("search" to "a b&c", "email" to "x+y@z.com", "limit" to "5").toList().sortedBy { it.first }.map { URLQueryItem(name = it.first, value = it.second) }
        assertEquals("email=x+y@z.com&limit=5&search=a%20b%26c", components.percentEncodedQuery)
        components.percentEncodedQuery = components.percentEncodedQuery?.replacingOccurrences(of = "+", with = "%2B")
        assertEquals("https://api.starkbank.com/v2/x?email=x%2By@z.com&limit=5&search=a%20b%26c", components.url!!.absoluteString)
    }

    @Test
    fun urlComponentsReadQueryItems() {
        val components = URLComponents(url = URL(string = "https://s.com/reset?info=QUJD%3D&flag")!!, resolvingAgainstBaseURL = false)!!
        assertEquals(listOf(URLQueryItem("info", "QUJD="), URLQueryItem("flag", null)), components.queryItems)
        assertNull(URLComponents(string = "https://s.com")!!.queryItems)
    }

    // Data

    @Test
    fun dataComparesByContentAndEncodesBase64() {
        assertEquals(Data(listOf(1, 2)), Data(listOf(1, 2)))
        assertFalse(Data(listOf(1, 2)) == Data(listOf(1, 3)))
        assertEquals(Data("pass".utf8), Data("pass".utf8))
        assertEquals("a2V5", Data("key".utf8).base64EncodedString())
        assertEquals(Data("key".utf8), Data(base64Encoded = "a2V5"))
        assertNull(Data(base64Encoded = "a2V"))
        assertNull(Data(base64Encoded = "a2V5!!!!"))
        assertEquals(Data("key".utf8), Data(base64Encoded = "a2V5\n", options = Data.Base64DecodingOptions(Data.Base64DecodingOptions.ignoreUnknownCharacters)))
        assertNull(Data(base64Encoded = "@@@", options = Data.Base64DecodingOptions(Data.Base64DecodingOptions.ignoreUnknownCharacters)))
        assertEquals(Data(listOf()), Data(base64Encoded = ""))
        assertEquals(Data(), Data(listOf<Int>()))
    }

    @Test
    fun dataSubscriptsAppendAndSlice() {
        val data = Data(count = 3)
        assertEquals(3, data.count)
        data[1] = 200
        data.append(Data(listOf(7)))
        data.append(contentsOf = listOf(8, 9))
        assertEquals(6, data.count)
        assertEquals(200, data[1])
        assertEquals(Data(listOf(200, 0, 7)), data[1 until 4])
        assertTrue(data.starts(with = Data(listOf(0, 200))))
        assertFalse(data.starts(with = Data(listOf(1))))
        assertEquals(listOf(0, 200, 0, 7, 8, 9), data.toList())
        val copy = data.copy()
        data[0] = 1
        assertEquals(0, copy[0])
        assertTrue(Data().isEmpty)
    }

    @Test
    fun dataWritesAndReadsFiles() {
        val folder = FileManager.default.temporaryDirectory.appendingPathComponent("foundationTest-" + UUID().uuidString, isDirectory = true)
        FileManager.default.createDirectory(at = folder, withIntermediateDirectories = true)
        val file = folder.appendingPathComponent("a.bin")
        Data(listOf(0, 1, 2)).write(to = file, options = Data.WritingOptions(Data.WritingOptions.atomic, Data.WritingOptions.completeFileProtection))
        assertTrue(FileManager.default.fileExists(atPath = file.path))
        assertEquals(Data(listOf(0, 1, 2)), Data(contentsOf = file))
        assertEquals(1, File(folder.path).listFiles()!!.size)
        FileManager.default.removeItem(at = folder)
        assertFalse(FileManager.default.fileExists(atPath = folder.path))
        assertThrows(Exception::class.java) { FileManager.default.removeItem(at = folder) }
        assertNull(tryOrNull { Data(contentsOf = file) })
    }

    // UUID, IndexPath, NSNull

    @Test
    fun uuidIsUpperCaseAndParsesBack() {
        val id = UUID()
        assertEquals(36, id.uuidString.length)
        assertEquals(id.uuidString.uppercase(), id.uuidString)
        assertEquals(id, UUID(uuidString = id.uuidString))
        assertNull(UUID(uuidString = "nope"))
    }

    @Test
    fun indexPathIsOrderedBySectionThenRow() {
        assertEquals(IndexPath(row = 1, section = 0), IndexPath(item = 1, section = 0))
        assertEquals(1, IndexPath(row = 1, section = 0).item)
        assertTrue(IndexPath(row = 9, section = 0) < IndexPath(row = 0, section = 1))
        assertEquals(listOf(IndexPath(0, 0), IndexPath(1, 0)), listOf(IndexPath(1, 0), IndexPath(0, 0)).sorted())
    }

    @Test
    fun nsNullEqualsItselfAndNsNumberIsANumber() {
        assertEquals(NSNull(), NSNull())
        assertFalse(NSNull().equals(null))
        assertEquals(4, NSNumber(value = 4))
        assertTrue(NSDictionary(mapOf("a" to listOf(1, 2), "b" to 1.0)).isEqual(to = mapOf("a" to listOf(1L, 2L), "b" to 1)))
        assertFalse(NSDictionary(mapOf("a" to 1)).isEqual(to = mapOf("a" to 2)))
    }

    // Character set

    @Test
    fun characterSetsAnswerForScalars() {
        assertTrue(CharacterSet.alphanumerics.contains(UnicodeScalar('é'.code)))
        assertFalse(CharacterSet.alphanumerics.contains(UnicodeScalar('-'.code)))
        assertTrue(CharacterSet.whitespaces.contains(UnicodeScalar(' '.code)))
        assertFalse(CharacterSet.whitespaces.contains(UnicodeScalar('\n'.code)))
        assertTrue(CharacterSet.whitespacesAndNewlines.contains(UnicodeScalar('\n'.code)))
        assertEquals("1234", "(12) 34-".unicodeScalars.filter { !CharacterSet(charactersIn = " .-/()").contains(it) }.let { String(it) })
    }

    // Locale

    @Test
    fun localeNamesRegionsInItsLanguage() {
        assertEquals("Brazil", Locale(identifier = "en").localizedString(forRegionCode = "BR"))
        assertNull(Locale(identifier = "en").localizedString(forRegionCode = "ZZZZ"))
        assertEquals("pt", Locale(identifier = "pt").languageCode)
        assertTrue(Locale.preferredLanguages.isNotEmpty())
    }

    // Errors and URLError

    @Test
    fun errorsAreCaughtAsSwiftErrors() {
        class NotOpened : Error()
        val caught = try {
            throw NotOpened()
        } catch (error: Error) {
            error
        }
        assertTrue(caught is NotOpened)
        assertNull(tryOrNull { throw NotOpened() })
        assertEquals(5, tryOrNull { 5 })
        val offline = setOf(URLError.Code.notConnectedToInternet, URLError.Code.networkConnectionLost)
        assertTrue(offline.contains((URLError(URLError.Code.notConnectedToInternet) as Error as? URLError)!!.code))
        assertEquals(-1009, URLError.Code.notConnectedToInternet.rawValue)
        assertEquals(URLError.Code.timedOut, URLError.Code(rawValue = -1001))
    }

    // A metatype is one per type in Swift; two KClass objects of one class are the same identifier.
    @Test
    fun anObjectIdentifierOfATypeIsTheTypes() {
        val map = mapOf(ObjectIdentifier(String::class) to "text", ObjectIdentifier(Int::class) to "number")
        assertEquals("text", map[ObjectIdentifier("x"::class)])
        assertEquals("number", map[ObjectIdentifier(Int::class)])
        val first = StringBuilder("a")
        assertFalse(ObjectIdentifier(first) == ObjectIdentifier(StringBuilder("a")))
        assertTrue(ObjectIdentifier(first) == ObjectIdentifier(first))
    }

    private class Options(rawValue: Int) : OptionSet<Options>(rawValue) {

        override fun make(rawValue: Int): Options {
            return Options(rawValue)
        }
    }

    // copy() is Swift's struct copy; a bound copy writes a change back to its owner, as a property's does.
    @Test
    fun anOptionSetCopiesAndWritesThrough() {
        val original = Options(1)
        val copy = original.copy()
        copy.insert(Options(2))
        assertEquals(1, original.rawValue)
        var stored = Options(1)
        val bound = stored.bound { stored = it }
        bound.insert(Options(4))
        assertEquals(5, stored.rawValue)
        bound.remove(Options(1))
        assertEquals(4, stored.rawValue)
        assertEquals(2.0, CFTimeInterval(2), 0.0)
    }
}
