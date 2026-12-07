package Foundation

import Foundation.android.RemoteContents
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection


// Data(contentsOf:) as Foundation: a file URL reads the file, a data URL gives the bytes it carries,
// an https URL is one GET (here through a fake connection), any other scheme throws. Plain JVM: no
// network security policy, so no cleartext.
class DataContentsOfTest {

    private val realOpener = RemoteContents.opener
    private val opened = mutableListOf<String>()

    @After
    fun restoreOpener() {
        RemoteContents.opener = realOpener
    }

    @Test
    fun aFileUrlReadsTheFile() {
        val file = File.createTempFile("contentsOf", ".bin")
        file.writeBytes(byteArrayOf(0, 1, 2))
        try {
            assertEquals(Data(listOf(0, 1, 2)), Data(contentsOf = URL(fileURLWithPath = file.path)))
        } finally {
            file.delete()
        }
    }

    @Test
    fun aDataUrlGivesTheBytesItCarriesWithoutTouchingTheNetwork() {
        answer(mapOf())
        assertEquals(Data(listOf(0, 1, 2)), Data(contentsOf = URL(string = "data:image/png;base64,AAEC")!!))
        assertEquals(Data(listOf(97, 32, 98)), Data(contentsOf = URL(string = "data:,a%20b")!!))
        assertTrue(opened.isEmpty())
    }

    @Test
    fun aMalformedDataUrlThrows() {
        for (address in listOf("data:image/png;base64", "data:image/png;base64,AAE")) {
            val error = assertThrows(URLError::class.java) { Data(contentsOf = URL(string = address)!!) }
            assertEquals(address, URLError.Code.badURL, error.code)
        }
    }

    @Test
    fun anHttpsUrlIsFetchedWithOneGet() {
        answer(mapOf("https://stark.example/qr.png" to FakeConnection(status = 200, body = byteArrayOf(9, 8))))
        val data = Data(contentsOf = URL(string = "https://stark.example/qr.png")!!)
        assertEquals(Data(listOf(9, 8)), data)
        assertEquals(listOf("GET https://stark.example/qr.png"), opened)
    }

    @Test
    fun anAnswerThatIsNotA2xxThrows() {
        answer(mapOf("https://stark.example/qr.png" to FakeConnection(status = 404, body = byteArrayOf(1))))
        val error = assertThrows(URLError::class.java) { Data(contentsOf = URL(string = "https://stark.example/qr.png")!!) }
        assertEquals(URLError.Code.badServerResponse, error.code)
    }

    @Test
    fun redirectsAreFollowedOnlyToHttps() {
        answer(mapOf(
            "https://stark.example/a" to FakeConnection(status = 302, location = "https://cdn.stark.example/b"),
            "https://cdn.stark.example/b" to FakeConnection(status = 200, body = byteArrayOf(7))
        ))
        assertEquals(Data(listOf(7)), Data(contentsOf = URL(string = "https://stark.example/a")!!))
        opened.clear()
        answer(mapOf("https://stark.example/a" to FakeConnection(status = 302, location = "http://stark.example/b")))
        assertThrows(URLError::class.java) { Data(contentsOf = URL(string = "https://stark.example/a")!!) }
        assertEquals(listOf("GET https://stark.example/a"), opened)
    }

    @Test
    fun cleartextAndOtherSchemesThrowWithoutTouchingTheNetwork() {
        answer(mapOf())
        val http = assertThrows(URLError::class.java) { Data(contentsOf = URL(string = "http://stark.example/qr.png")!!) }
        assertEquals(URLError.Code.appTransportSecurityRequiresSecureConnection, http.code)
        for (address in listOf("ftp://stark.example/qr.png", "content://x/y")) {
            val error = assertThrows(URLError::class.java) { Data(contentsOf = URL(string = address)!!) }
            assertEquals(address, URLError.Code.unsupportedURL, error.code)
        }
        assertTrue(opened.isEmpty())
    }

    @Test
    fun aBodyPastTheCapThrows() {
        val big = object : InputStream() {
            private var left = RemoteContents.maxBytes + 1

            override fun read(): Int {
                return if (left-- > 0) 0 else -1
            }
        }
        val error = assertThrows(URLError::class.java) { RemoteContents.readCapped(big) }
        assertEquals(URLError.Code.dataLengthExceedsMaximum, error.code)
        assertArrayEquals(byteArrayOf(1, 2), RemoteContents.readCapped(ByteArrayInputStream(byteArrayOf(1, 2))))
    }

    private fun answer(connections: Map<String, FakeConnection>) {
        RemoteContents.opener = { address ->
            val connection = connections[address.toString()] ?: throw AssertionError("unexpected $address")
            connection.address = address
            connection.log = opened
            connection
        }
    }

    private class FakeConnection(
        private val status: Int,
        private val body: ByteArray = ByteArray(0),
        private val location: String? = null
    ) : HttpURLConnection(null) {

        var address: java.net.URL? = null
        var log: MutableList<String>? = null

        override fun getResponseCode(): Int {
            log?.add("$method $address")
            return status
        }

        override fun getHeaderField(name: String?): String? {
            return if (name == "Location") location else null
        }

        override fun getContentLengthLong(): Long {
            return body.size.toLong()
        }

        override fun getInputStream(): InputStream {
            return ByteArrayInputStream(body)
        }

        override fun connect() {
        }

        override fun disconnect() {
        }

        override fun usingProxy(): Boolean {
            return false
        }
    }
}
