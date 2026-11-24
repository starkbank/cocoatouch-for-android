package Foundation


class URLError(val code: Code) : Exception("URLError ${code.rawValue}") {

    enum class Code(val rawValue: Int) {
        unknown(-1),
        cancelled(-999),
        badURL(-1000),
        timedOut(-1001),
        unsupportedURL(-1002),
        cannotFindHost(-1003),
        cannotConnectToHost(-1004),
        networkConnectionLost(-1005),
        dnsLookupFailed(-1006),
        httpTooManyRedirects(-1007),
        badServerResponse(-1011),
        notConnectedToInternet(-1009),
        dataNotAllowed(-1020),
        appTransportSecurityRequiresSecureConnection(-1022),
        dataLengthExceedsMaximum(-1103),
        secureConnectionFailed(-1200);

        companion object {

            operator fun invoke(rawValue: Int): Code? {
                return entries.firstOrNull { it.rawValue == rawValue }
            }
        }
    }

    val localizedDescription: String
        get() {
            return "The operation couldn’t be completed. (NSURLErrorDomain error ${code.rawValue}.)"
        }
}
