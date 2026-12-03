package Foundation


// The app sets `URLCache.shared = URLCache(memoryCapacity = 0, diskCapacity = 0)`. URLSession
// here never caches responses, whatever the capacities, so nothing is ever stored.
class URLCache(val memoryCapacity: Int, val diskCapacity: Int, val diskPath: String? = null) {

    companion object {
        var shared: URLCache = URLCache(memoryCapacity = 0, diskCapacity = 0)
    }

    // What a URLProtocol says may be kept of the answer it hands over. Nothing is kept here.
    enum class StoragePolicy {
        allowed,
        allowedInMemoryOnly,
        notAllowed
    }
}
