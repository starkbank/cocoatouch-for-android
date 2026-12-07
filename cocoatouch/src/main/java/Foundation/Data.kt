package Foundation

import Foundation.android.RemoteContents
import java.io.File
import java.io.IOException
import java.util.Base64


// Bytes, compared by content. A Kotlin object is shared where a Swift struct is copied: call
// `copy()` where the Swift relies on the copy before an `append` or a subscript write.
class Data(private var storage: ByteArray) : Iterable<Int> {

    class Base64DecodingOptions private constructor(rawValue: Int) : OptionSet<Base64DecodingOptions>(rawValue) {

        constructor(vararg members: Base64DecodingOptions) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): Base64DecodingOptions {
            return Base64DecodingOptions(rawValue)
        }

        companion object {
            val ignoreUnknownCharacters = Base64DecodingOptions(1)
        }
    }

    class WritingOptions private constructor(rawValue: Int) : OptionSet<WritingOptions>(rawValue) {

        constructor(vararg members: WritingOptions) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): WritingOptions {
            return WritingOptions(rawValue)
        }

        companion object {
            val atomic = WritingOptions(1)
            val withoutOverwriting = WritingOptions(2)
            val completeFileProtection = WritingOptions(4)
        }
    }

    companion object {

        operator fun invoke(): Data {
            return Data(ByteArray(0))
        }

        // `Data(count: n)` is n zero bytes.
        operator fun invoke(count: Int): Data {
            return Data(ByteArray(count))
        }

        // `Data([1, 2])` and `Data(text.utf8)`: every element is a byte, 0 to 255.
        operator fun invoke(bytes: List<Int>): Data {
            return Data(ByteArray(bytes.size) { bytes[it].toByte() })
        }

        operator fun invoke(bytes: UTF8View): Data {
            return Data(bytes.toByteArray().copyOf())
        }

        operator fun invoke(base64Encoded: String, options: Base64DecodingOptions = Base64DecodingOptions()): Data? {
            var text = base64Encoded
            if (options.contains(Base64DecodingOptions.ignoreUnknownCharacters)) {
                text = text.filter { it.isLetterOrDigit() && it.code < 128 || it == '+' || it == '/' || it == '=' }
                // A text with no base64 in it at all is not base64 content: nil, not empty data (as the
                // app's tests state, CorporatePurchaseDetailTests.testSharedFileIsRemovedAfterwards).
                if (text.isEmpty() && base64Encoded.isNotEmpty()) {
                    return null
                }
            }
            if (text.length % 4 != 0) {
                return null
            }
            return try {
                Data(Base64.getDecoder().decode(text))
            } catch (error: IllegalArgumentException) {
                null
            }
        }

        // Reads a file, an asset of the main bundle (a `Bundle.main.url(...)` address), the bytes a
        // data: address carries (the API's QR codes), or an http(s) address synchronously, as
        // Foundation does (RemoteContents: never on the main thread). Any other scheme, or no
        // scheme, throws, as does anything it cannot read.
        operator fun invoke(contentsOf: URL): Data {
            val assetPath = Bundle.assetPath(contentsOf)
            if (assetPath != null) {
                val stream = Bundle.main.open(assetPath) ?: throw IOException("no such resource: $assetPath")
                return Data(stream.use { it.readBytes() })
            }
            val scheme = contentsOf.scheme?.lowercase()
            if (scheme == "file") {
                return Data(File(contentsOf.path).readBytes())
            }
            if (scheme == "data") {
                return dataAddressContents(contentsOf.absoluteString)
            }
            if (scheme == "https" || scheme == "http") {
                return Data(RemoteContents.read(contentsOf))
            }
            throw URLError(URLError.Code.unsupportedURL)
        }

        // RFC 2397: what follows the first comma, base64 when the header ends in ";base64" and
        // percent-encoded text otherwise. A malformed address throws, as Foundation does.
        private fun dataAddressContents(address: String): Data {
            val comma = address.indexOf(',')
            if (comma < 0) {
                throw URLError(URLError.Code.badURL)
            }
            val payload = URL.percentDecode(address.substring(comma + 1))
            if (!address.substring(0, comma).endsWith(";base64", ignoreCase = true)) {
                return Data(payload.toByteArray(Charsets.UTF_8))
            }
            return Data(base64Encoded = payload, options = Base64DecodingOptions.ignoreUnknownCharacters) ?: throw URLError(URLError.Code.badURL)
        }
    }

    val count: Int
        get() {
            return storage.size
        }

    val isEmpty: Boolean
        get() {
            return storage.isEmpty()
        }

    operator fun get(index: Int): Int {
        return storage[index].toInt() and 0xFF
    }

    operator fun set(index: Int, value: Int) {
        storage[index] = value.toByte()
    }

    operator fun get(range: IntRange): Data {
        return Data(storage.copyOfRange(range.first, range.last + 1))
    }

    fun subdata(`in`: IntRange): Data {
        return get(`in`)
    }

    fun append(other: Data) {
        storage += other.storage
    }

    fun append(contentsOf: List<Int>) {
        storage += ByteArray(contentsOf.size) { contentsOf[it].toByte() }
    }

    fun append(byte: Int) {
        storage += byte.toByte()
    }

    fun starts(with: Data): Boolean {
        return with.count <= count && with.storage.indices.all { with.storage[it] == storage[it] }
    }

    fun starts(with: List<Int>): Boolean {
        return with.size <= count && with.indices.all { with[it] == get(it) }
    }

    fun base64EncodedString(): String {
        return Base64.getEncoder().encodeToString(storage)
    }

    fun write(to: URL, options: WritingOptions = WritingOptions()) {
        val file = File(to.path)
        if (options.contains(WritingOptions.withoutOverwriting) && file.exists()) {
            throw IOException("file exists: ${file.path}")
        }
        if (!options.contains(WritingOptions.atomic)) {
            file.writeBytes(storage)
            return
        }
        // Written beside the target and renamed, so a reader never sees half a file.
        val temporary = File(file.parentFile, "." + file.name + "." + java.util.UUID.randomUUID())
        temporary.writeBytes(storage)
        if (!temporary.renameTo(file)) {
            temporary.delete()
            throw IOException("cannot replace: ${file.path}")
        }
    }

    fun <R> withUnsafeMutableBytes(body: (UnsafeMutableRawBufferPointer) -> R): R {
        return body(UnsafeMutableRawBufferPointer(storage))
    }

    fun toByteArray(): ByteArray {
        return storage.copyOf()
    }

    fun copy(): Data {
        return Data(storage.copyOf())
    }

    override fun iterator(): Iterator<Int> {
        return object : Iterator<Int> {
            private var index = 0

            override fun hasNext(): Boolean {
                return index < storage.size
            }

            override fun next(): Int {
                return get(index++)
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        return other is Data && other.storage.contentEquals(storage)
    }

    override fun hashCode(): Int {
        return storage.contentHashCode()
    }

    override fun toString(): String {
        return "$count bytes"
    }
}

// `data as NSData` is `data`.
typealias NSData = Data
