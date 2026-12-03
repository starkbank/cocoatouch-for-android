package Foundation.android

import Foundation.URL
import Foundation.URLError
import android.security.NetworkSecurityPolicy
import java.io.InputStream
import java.net.HttpURLConnection


// What `Data(contentsOf:)` does with an http(s) address, as Foundation does: one synchronous GET on
// the calling thread (never the main one: Android throws there), no cache, and an error for anything
// but a 2xx. Plain http only where the app's network security config allows cleartext; redirects only
// to https; at most `maxBytes`.
internal object RemoteContents {

    const val maxBytes = 10 * 1024 * 1024
    private const val maxRedirects = 5
    private const val connectTimeoutMillis = 15_000
    private const val readTimeoutMillis = 30_000

    // The network side, replaced by tests.
    var opener: (java.net.URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }

    fun read(url: URL): ByteArray {
        var address = java.net.URL(url.absoluteString)
        for (attempt in 0..maxRedirects) {
            checkAllowed(address, isRedirect = attempt > 0)
            val connection = opener(address)
            try {
                connection.requestMethod = "GET"
                connection.useCaches = false
                connection.instanceFollowRedirects = false
                connection.connectTimeout = connectTimeoutMillis
                connection.readTimeout = readTimeoutMillis
                val status = connection.responseCode
                if (status in 300..399) {
                    val location = connection.getHeaderField("Location") ?: throw URLError(URLError.Code.badServerResponse)
                    address = java.net.URL(address, location)
                    continue
                }
                if (status !in 200..299) {
                    throw URLError(URLError.Code.badServerResponse)
                }
                if (connection.contentLengthLong > maxBytes) {
                    throw URLError(URLError.Code.dataLengthExceedsMaximum)
                }
                return connection.inputStream.use { readCapped(it) }
            } finally {
                connection.disconnect()
            }
        }
        throw URLError(URLError.Code.httpTooManyRedirects)
    }

    // https always; http only first-hand and only where cleartext is allowed (never, in this app).
    private fun checkAllowed(address: java.net.URL, isRedirect: Boolean) {
        val scheme = address.protocol.lowercase()
        if (scheme == "https") {
            return
        }
        if (scheme == "http" && !isRedirect && isCleartextPermitted(address.host)) {
            return
        }
        throw URLError(if (scheme == "http") URLError.Code.appTransportSecurityRequiresSecureConnection else URLError.Code.unsupportedURL)
    }

    private fun isCleartextPermitted(host: String): Boolean {
        val policy: NetworkSecurityPolicy? = NetworkSecurityPolicy.getInstance()
        return policy?.isCleartextTrafficPermitted(host) == true
    }

    // The body, refused past maxBytes whatever Content-Length said.
    fun readCapped(stream: InputStream): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) {
                return output.toByteArray()
            }
            if (output.size() + count > maxBytes) {
                throw URLError(URLError.Code.dataLengthExceedsMaximum)
            }
            output.write(buffer, 0, count)
        }
    }
}
