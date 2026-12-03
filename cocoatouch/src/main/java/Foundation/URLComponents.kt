package Foundation


data class URLQueryItem(val name: String, val value: String? = null)


class URLComponents private constructor(
    var scheme: String?,
    var host: String?,
    var port: Int?,
    var user: String?,
    var path: String,
    var percentEncodedQuery: String?,
    var fragment: String?
) {

    companion object {

        // Allowed in a query item as written; `&`, `=`, `#`, `%` and spaces are escaped, `+` is left alone.
        private const val queryAllowed = "-._~!$'()*+,;:@/?"

        operator fun invoke(string: String): URLComponents? {
            val url = URL(string = string) ?: return null
            return from(url)
        }

        operator fun invoke(url: URL, resolvingAgainstBaseURL: Boolean): URLComponents? {
            return from(url)
        }

        private fun from(url: URL): URLComponents {
            val parts = UrlParts.parse(url.absoluteString)
            return URLComponents(url.scheme, url.host, url.port, url.user, parts.path, parts.query, parts.fragment)
        }
    }

    // Reading decodes each item; writing encodes it. A query that is not "name=value&..." reads as items with no value.
    var queryItems: List<URLQueryItem>?
        get() {
            val query = percentEncodedQuery ?: return null
            if (query.isEmpty()) {
                return listOf()
            }
            return query.split('&').map { pair ->
                val equals = pair.indexOf('=')
                if (equals < 0) {
                    return@map URLQueryItem(name = URL.percentDecode(pair), value = null)
                }
                URLQueryItem(name = URL.percentDecode(pair.substring(0, equals)), value = URL.percentDecode(pair.substring(equals + 1)))
            }
        }
        set(newValue) {
            if (newValue == null) {
                percentEncodedQuery = null
                return
            }
            percentEncodedQuery = newValue.joinToString("&") { item ->
                val name = URL.percentEncode(item.name, queryAllowed)
                if (item.value == null) name else name + "=" + URL.percentEncode(item.value, queryAllowed)
            }
        }

    val url: URL?
        get() {
            val builder = StringBuilder()
            if (scheme != null) {
                builder.append(scheme).append(':')
            }
            if (host != null || user != null || port != null) {
                builder.append("//")
                if (user != null) {
                    builder.append(user).append('@')
                }
                builder.append(host ?: "")
                if (port != null) {
                    builder.append(':').append(port)
                }
            }
            builder.append(path)
            if (percentEncodedQuery != null) {
                builder.append('?').append(percentEncodedQuery)
            }
            if (fragment != null) {
                builder.append('#').append(fragment)
            }
            return URL(string = builder.toString())
        }
}
