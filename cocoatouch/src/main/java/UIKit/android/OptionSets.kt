package UIKit.android

import Foundation.OptionSet


// The raw value of `T(T.a, T.b)`.
internal fun combinedRawValue(members: Array<out OptionSet<*>>): Int {
    var raw = 0
    for (member in members) {
        raw = raw or member.rawValue
    }
    return raw
}
