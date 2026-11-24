package Foundation

import kotlin.reflect.KClass


class URLSessionConfiguration private constructor(val isEphemeral: Boolean) {

    companion object {

        val default: URLSessionConfiguration
            get() {
                return URLSessionConfiguration(false)
            }

        val ephemeral: URLSessionConfiguration
            get() {
                return URLSessionConfiguration(true)
            }
    }

    var protocolClasses: List<KClass<out URLProtocol>>? = null
    var timeoutIntervalForRequest: TimeInterval = 60.0
    var requestCachePolicy: URLRequest.CachePolicy = URLRequest.CachePolicy.useProtocolCachePolicy
    var urlCache: URLCache? = null
    var httpAdditionalHeaders: Map<String, String>? = null
}
