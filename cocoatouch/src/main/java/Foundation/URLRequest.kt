package Foundation


class URLRequest(
    var url: URL?,
    var cachePolicy: CachePolicy = CachePolicy.useProtocolCachePolicy,
    var timeoutInterval: TimeInterval = 60.0
) {

    enum class CachePolicy {
        useProtocolCachePolicy,
        reloadIgnoringLocalCacheData,
        reloadIgnoringLocalAndRemoteCacheData,
        returnCacheDataElseLoad,
        returnCacheDataDontLoad,
        reloadRevalidatingCacheData
    }

    var httpMethod: String? = "GET"
    var httpBody: Data? = null
    var allHTTPHeaderFields: Map<String, String>? = null

    // Header names are case-insensitive: a value for an existing name replaces it. nil removes it.
    fun setValue(value: String?, forHTTPHeaderField: String) {
        val headers = LinkedHashMap(allHTTPHeaderFields ?: mapOf())
        headers.keys.removeAll { it.equals(forHTTPHeaderField, ignoreCase = true) }
        if (value != null) {
            headers[forHTTPHeaderField] = value
        }
        allHTTPHeaderFields = if (headers.isEmpty()) null else headers
    }

    fun addValue(value: String, forHTTPHeaderField: String) {
        val current = this.value(forHTTPHeaderField = forHTTPHeaderField)
        setValue(if (current == null) value else "$current,$value", forHTTPHeaderField = forHTTPHeaderField)
    }

    fun value(forHTTPHeaderField: String): String? {
        return allHTTPHeaderFields?.entries?.firstOrNull { it.key.equals(forHTTPHeaderField, ignoreCase = true) }?.value
    }

    // A struct in Swift: the copy a protocol or a test may change.
    fun copy(): URLRequest {
        val result = URLRequest(url, cachePolicy, timeoutInterval)
        result.httpMethod = httpMethod
        result.httpBody = httpBody
        result.allHTTPHeaderFields = allHTTPHeaderFields
        return result
    }
}
