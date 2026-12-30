# CocoaTouch for Android: architecture

Apple's UIKit and Foundation API in Kotlin, over Android views, so an iOS app's Swift files translate to Kotlin line by line (see the repository's `CLAUDE.md` for the translation rules: they define how every Apple signature is written in Kotlin).

This module started as a copy of `starkbank/cocoatouch-for-android` (commit f71e430). That version wrapped Fragments and Android layout XML behind a UIKit-like API that differed from Apple's (`setHidden()`, `@IBOutlet(R.id.x)`). Here the API is Apple's own, the Apple `.xib` is read as it is, and layout is Auto Layout. Legacy classes are replaced, not kept beside the new ones.

## The API rule

The required surface is exactly what the app uses: every UIKit/Foundation type and member referenced in `~/.cache/stark-android-port/ios-development/Stark` and `StarkTests` (grep them). Implement those with Apple's names, labels, nesting, defaults and behaviour. Nothing speculative beyond that.

## Packages (Kotlin `package` names, capitalised on purpose so the app writes `import UIKit.*`)

```
cocoatouch/src/main/java/
  Foundation/        Swift standard library shims, Foundation, CoreGraphics value types (CGFloat, CGPoint, CGSize, CGRect, CGAffineTransform), Dispatch
  UIKit/             UIKit, plus QuartzCore (CALayer...) since Swift gets it through UIKit
  UIKit/autolayout/  package UIKit.autolayout: the Cassowary solver and the layout engine (internal machinery)
  UIKit/nib/         package UIKit.nib: the xib parser and object builder (internal machinery)
  UIKit/android/     package UIKit.android: the Activity, the widgets (Android View subclasses), the bundle reader
  PDFKit/ PassKit/ LocalAuthentication/ ...   only if the app's Utils need the type names; prefer keeping Android APIs inside the app's Utils
```

One public class per file, file named after it; small related value types may share a file (`CGGeometry.kt`).

## Contracts every part relies on

1. **Units.** Every UIKit number is in points, a `CGFloat` (`Double`). One point is one Android dp. Conversion to pixels happens only where a widget is touched, through `UIScreen.main.scale` (the display density). Fonts are the one exception: a font's points are sp, converted by Android (`TextRendering.textPixels`), so text follows the system's font size and takes more points than its point size says; the application meta-data `UIFontScaleAllowed` set to `false` keeps it in dp.

2. **A UIView owns one Android view.** `val widget: UIViewWidget` (in `UIKit.android`), a `ViewGroup` created in the UIView constructor from `UIApplication.shared.context`. The widget keeps a back reference (`widget.owner`), so walking Android views always finds the same UIView object: `superview`, `subviews`, `window`, `hitTest` are identity-stable. A control that needs a native Android view (TextView for UILabel, EditText for UITextField, ...) adds it INSIDE its own widget as `nativeView`, filling the bounds; the UIView's subviews are the widget's other children, drawn above it. So every UIView, even a label, can have subviews, a background, a corner radius, a border and a transform, uniformly.

3. **Drawing.** `UIViewWidget` draws what `CALayer` says: `backgroundColor`, `cornerRadius` (+ `maskedCorners`, `cornerCurve` ignored), `borderWidth`/`borderColor`, `shadow*`, `masksToBounds`/`clipsToBounds` (outline clipping), `opacity`, sublayers (`CAShapeLayer`, `CAGradientLayer`) in order under the subviews, `draw(_ rect:)` overrides via a `CGContext` over `android.graphics.Canvas`. `alpha`, `isHidden`, `transform` map to the widget's alpha, visibility and matrix.

4. **Frames are the truth.** Every UIView has `frame`/`bounds`/`center` in points, in its superview's coordinates. `UIViewWidget.onMeasure`/`onLayout` never compute anything themselves: they place each child widget at its UIView's frame. Frames are written by, in this order of precedence: the Auto Layout engine (views with `translatesAutoresizingMaskIntoConstraints == false`, or any view constraints touch), the autoresizing mask (when the superview's bounds change), and code (`view.frame = ...`, `layoutSubviews()` overrides).

5. **The layout pass.** `UIView.layoutIfNeeded()` / `setNeedsLayout()` as on iOS. A pass runs from a layout root (a window's root view, or the topmost view of a detached tree such as a cell being sized): `updateConstraints` -> the engine solves every constraint of the subtree in ONE solver and writes frames -> `layoutSubviews()` top-down (default implementation does nothing more) -> `viewWillLayoutSubviews`/`viewDidLayoutSubviews` on the owning controllers. Android drives it: the root widget's `onMeasure` gives the root its size and runs the pass; `requestLayout()` is what `setNeedsLayout()` schedules. `systemLayoutSizeFitting`, `sizeThatFits`, `intrinsicContentSize`, content hugging and compression resistance behave as on iOS; a multi-line label's height follows its solved width (two-pass, `preferredMaxLayoutWidth`).

6. **The engine's view of a view** is the interface `UIKit.autolayout.LayoutItem` (a UIView or a UILayoutGuide): it has the anchors' variables (left, top, width, height in the solver; the others derived), an optional intrinsic size with its four priorities, and its parent item. The solver itself (`UIKit.autolayout.Solver`, Cassowary) is pure Kotlin with no Android or UIKit import, and has JVM unit tests.

7. **Nibs.** `UINib(nibName:bundle:).instantiate(withOwner:options:)` parses the Apple xib from the main bundle (`Bundle.main`, the APK's assets, indexed by `Bundle.index`; parsed documents are cached) and builds the objects as `init(coder:)` would: each element by its class (`customClass` resolved with `Class.forName`, in the default package first, then `UIKit`), constructed through its `constructor(coder: NSCoder)`; properties, colours, fonts, images, `buttonConfiguration`, `userDefinedRuntimeAttributes`, constraints (real `NSLayoutConstraint`s, with identifiers, priorities and the safe area / layout margin guides), gesture recognizers. Then connections by name through reflection, private members and superclasses included: `outlet` (a field/property of that name), `outletCollection` (a `List`), `action` (the method named as the selector before its first colon, with zero or one parameter, for the control events given). Then `awakeFromNib()` on every object, then the top-level objects are returned in document order. A missing class, outlet or action throws with the xib's name, the object's id and the name that was not found.
   `UIViewController(nibName: nil, bundle: nil)` loads, on first access of `view`, the xib named after its class (walking up its superclasses), with itself as File's Owner; with no xib anywhere it gets a plain `UIView`.

8. **View controllers are plain objects** in one Activity (`UIKit.android.UIActivity`, declared by the library's manifest; no Fragments). The Activity builds `UIApplication.shared`, instantiates the app delegate named in the manifest meta-data `UIApplicationDelegate` (the app's `AppDelegate`), and runs UIKit's launch sequence (`application(_:didFinishLaunchingWithOptions:)`, scene connection with a `UIWindowScene`, `UIWindow`, `rootViewController`, `makeKeyAndVisible()`). UIKit owns the lifecycle (`viewDidLoad`, appearance callbacks, containment, `present`/`dismiss` with presentation styles, sheets with detents, transitions, navigation stacks). Android's Back acts on what is on show (`BackRoute`): it pops or dismisses what a swipe back or a swipe down would on iOS, holds what the app does not let go, and does what the controller on show says when it implements `UIBackPolicyProvider`. The Activity handles all configuration changes itself (no recreation); a killed process starts again from the window's root, as an iOS relaunch does, and the link that started the old one is not handed over again. Window insets become `safeAreaInsets`; the keyboard becomes `keyboardLayoutGuide` and the keyboard notifications.

9. **Threads.** `DispatchQueue.main` is the Android main looper. UIKit is main-thread only. `URLSession` calls back on a background queue as on iOS.

10. **Tests.** Anything pure (solver, parser, Foundation) has JVM unit tests under `cocoatouch/src/test`. View code is written so it also runs under Robolectric (no reliance on a real GPU or device services in constructors).

## Kotlin forms for what Swift has and Kotlin lacks

Listed and kept current in [README.md](README.md).
