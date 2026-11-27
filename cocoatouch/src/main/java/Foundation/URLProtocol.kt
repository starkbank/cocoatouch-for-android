package Foundation

import kotlin.reflect.KClass


interface URLProtocolClient {

    fun urlProtocol(`protocol`: URLProtocol, didFailWithError: Error)

    fun urlProtocol(`protocol`: URLProtocol, didReceive: URLResponse)

    // Foundation's own form. No answer is cached here, so the policy changes nothing.
    fun urlProtocol(`protocol`: URLProtocol, didReceive: URLResponse, cacheStoragePolicy: URLCache.StoragePolicy) {
        urlProtocol(`protocol`, didReceive = didReceive)
    }

    fun urlProtocol(`protocol`: URLProtocol, didLoad: Data)

    fun urlProtocolDidFinishLoading(`protocol`: URLProtocol)
}


// A fake transport. Subclass with no arguments (`class Failing : URLProtocol()`); Swift's
// `class func canInit(with:)` and `canonicalRequest(for:)` are instance functions here, called on
// a throwaway instance. Register it with `URLProtocol.registerClass(Failing::class)` (the shared
// session) or `configuration.protocolClasses = listOf(Failing::class)`.
open class URLProtocol(
    request: URLRequest = URLRequest(url = null),
    cachedResponse: Any? = null,
    client: URLProtocolClient? = null
) {

    var request: URLRequest = request
        internal set

    var client: URLProtocolClient? = client
        internal set

    companion object {

        private val registered = java.util.concurrent.CopyOnWriteArrayList<KClass<out URLProtocol>>()

        fun registerClass(protocolClass: KClass<out URLProtocol>): Boolean {
            registered.add(0, protocolClass)
            return true
        }

        fun unregisterClass(protocolClass: KClass<out URLProtocol>) {
            registered.remove(protocolClass)
        }

        internal fun registeredClasses(): List<KClass<out URLProtocol>> {
            return registered.toList()
        }

        // The first class that takes the request, ready to load it.
        internal fun handler(classes: List<KClass<out URLProtocol>>, request: URLRequest, client: URLProtocolClient): URLProtocol? {
            for (protocolClass in classes) {
                val prototype = protocolClass.java.getDeclaredConstructor().also { it.isAccessible = true }.newInstance()
                if (!prototype.canInit(with = request)) {
                    continue
                }
                prototype.request = prototype.canonicalRequest(`for` = request)
                prototype.client = client
                return prototype
            }
            return null
        }
    }

    open fun canInit(with: URLRequest): Boolean {
        return false
    }

    open fun canonicalRequest(`for`: URLRequest): URLRequest {
        return `for`
    }

    open fun startLoading() {
    }

    open fun stopLoading() {
    }
}
