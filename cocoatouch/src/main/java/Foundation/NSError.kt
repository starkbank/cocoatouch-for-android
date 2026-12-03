package Foundation


open class NSError(
    val domain: String,
    val code: Int,
    val userInfo: Map<String, Any?> = mapOf()
) : Exception("$domain error $code") {

    val localizedDescription: String
        get() {
            return message ?: "$domain error $code"
        }
}
