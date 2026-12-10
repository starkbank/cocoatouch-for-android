package Foundation


const val NSUserActivityTypeBrowsingWeb = "NSUserActivityTypeBrowsingWeb"


class NSUserActivity(
    val activityType: String
) {

    var webpageURL: URL? = null
}
