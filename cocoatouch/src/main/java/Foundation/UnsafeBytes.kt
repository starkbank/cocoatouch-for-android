package Foundation

import java.security.SecureRandom


// Swift's raw memory over a Data's bytes: `data.withUnsafeMutableBytes { buffer in ... }`. The buffer
// shares the Data's storage, so what is written through it is written in the Data.
class UnsafeMutableRawPointer(val bytes: ByteArray)


typealias UInt8 = UByte


// `pointer.assumingMemoryBound(to: UInt8.self)`: the same bytes, read one by one (`pixels[index]`).
class UnsafeMutablePointer<Pointee> internal constructor(private val bytes: ByteArray) {

    operator fun get(index: Int): UByte {
        return bytes[index].toUByte()
    }
}


fun UnsafeMutableRawPointer.assumingMemoryBound(to: kotlin.reflect.KClass<UByte>): UnsafeMutablePointer<UByte> {
    return UnsafeMutablePointer(bytes)
}


class UnsafeMutableRawBufferPointer(val bytes: ByteArray) {

    val baseAddress: UnsafeMutableRawPointer?
        get() {
            if (bytes.isEmpty()) {
                return null
            }
            return UnsafeMutableRawPointer(bytes)
        }

    val count: Int
        get() {
            return bytes.size
        }
}


// `arc4random_buf(buffer, count)`: fills the first count bytes with random ones.
fun arc4random_buf(buf: UnsafeMutableRawPointer?, nbytes: Int) {
    val target = buf ?: return
    val random = ByteArray(minOf(nbytes, target.bytes.size))
    SecureRandom().nextBytes(random)
    random.copyInto(target.bytes)
}
