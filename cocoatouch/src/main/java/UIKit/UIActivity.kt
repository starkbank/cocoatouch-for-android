package UIKit

import Foundation.*


// Only what UIActivityViewController's completion names: the kind of activity chosen. On Android
// it is the package of the app the person shared to, when Android says.
open class UIActivity : NSObject() {

    data class ActivityType(val rawValue: String)
}
