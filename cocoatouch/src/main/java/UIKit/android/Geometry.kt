package UIKit.android

import Foundation.*


// The only place UIKit builds or takes apart Foundation's geometry and data types, so a change in
// their Kotlin shape is fixed here once.

internal fun makeRect(x: Double, y: Double, width: Double, height: Double): CGRect {
    return CGRect(x = x, y = y, width = width, height = height)
}

internal fun makePoint(x: Double, y: Double): CGPoint {
    return CGPoint(x = x, y = y)
}

internal fun makeSize(width: Double, height: Double): CGSize {
    return CGSize(width = width, height = height)
}

internal fun makeTransform(a: Double, b: Double, c: Double, d: Double, tx: Double, ty: Double): CGAffineTransform {
    return CGAffineTransform(a = a, b = b, c = c, d = d, tx = tx, ty = ty)
}

internal val CGRect.x0: Double
    get() = origin.x

internal val CGRect.y0: Double
    get() = origin.y

internal val CGRect.w: Double
    get() = size.width

internal val CGRect.h: Double
    get() = size.height

internal fun CGAffineTransform.isIdentityTransform(): Boolean {
    return a == 1.0 && b == 0.0 && c == 0.0 && d == 1.0 && tx == 0.0 && ty == 0.0
}

internal fun identityTransform(): CGAffineTransform {
    return makeTransform(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
}

internal fun dataBytes(data: Data): ByteArray {
    return data.toByteArray()
}

internal fun makeData(bytes: ByteArray): Data {
    return Data(bytes)
}

internal fun makeNotificationName(rawValue: String): Notification.Name {
    return Notification.Name(rawValue)
}

internal fun postNotification(name: Notification.Name, sender: Any?, userInfo: Map<Any, Any?>? = null) {
    NotificationCenter.default.post(name = name, `object` = sender, userInfo = userInfo)
}


// Struct write-through (scripts/portNotes/README.md): a struct-valued property's getter returns a
// fresh copy bound to its owner, so `view.frame.origin.y = 3` calls the setter with the change.
internal fun boundRect(value: CGRect, write: (CGRect) -> Unit): CGRect {
    value.onChange = { write(value.copy()) }
    return value
}
