package UIKit


// What a Swift protocol constrained to UIView (`protocol P: UIView`) extends in Kotlin:
// `interface P : UIViewProtocol`; `p.uiView` is the view where the class itself is needed.
interface UIViewProtocol {

    val uiView: UIView
}
