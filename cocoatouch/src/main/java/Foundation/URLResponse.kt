package Foundation


open class URLResponse(
    val url: URL?,
    val mimeType: String?,
    val expectedContentLength: Long,
    val textEncodingName: String?
)


class HTTPURLResponse(
    url: URL?,
    val statusCode: Int,
    val allHeaderFields: Map<String, String>
) : URLResponse(
    url,
    allHeaderFields.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value?.substringBefore(';')?.trim()?.lowercase(),
    allHeaderFields.entries.firstOrNull { it.key.equals("Content-Length", ignoreCase = true) }?.value?.toLongOrNull() ?: -1L,
    null
) {

    constructor(url: URL, statusCode: Int, httpVersion: String?, headerFields: Map<String, String>?) : this(url, statusCode, headerFields ?: mapOf())

    fun value(forHTTPHeaderField: String): String? {
        return allHeaderFields.entries.firstOrNull { it.key.equals(forHTTPHeaderField, ignoreCase = true) }?.value
    }
}
