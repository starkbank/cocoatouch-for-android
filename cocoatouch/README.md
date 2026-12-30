# CocoaTouch for Android

Apple's UIKit and Foundation API in Kotlin, over Android views, so the iOS app's Swift files translate to Kotlin line by line (`import Foundation.*`, `import UIKit.*`). How it is built: [ARCHITECTURE.md](ARCHITECTURE.md). How Swift is written in Kotlin in general: the repository's `CLAUDE.md`.

## Kotlin forms for what Swift has and Kotlin lacks

Use these forms; do not invent others. New ones are added here when they are decided.

- **OptionSet**: a class with a vararg constructor and the members as companion values: `[.flexibleWidth, .flexibleHeight]` is `UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)`, `[]` is `T()`, `.a` is `T.a`; `contains`, `union`, `intersection`, `subtracting`, `isEmpty`, compared by value (Foundation's `OptionSet`). `insert`/`remove` change the object: `saved = view.accessibilityTraits.copy()` where Swift keeps a copy; a view's `accessibilityTraits` getter returns a bound copy, so `view.accessibilityTraits.insert(.notEnabled)` sets the property again, as Swift's write-through does.
- **Failable initialisers** are `operator fun invoke` on the companion returning `T?`: `UIImage(named = "logo")`, `UIImage(systemName = "xmark")`, `UIImage(data = data)`, `UIColor(named = "chart0")`, `UIFont(name = "Pretendard-SemiBold", size = 16.0)`.
- **Raw-value enums** have `rawValue` and `companion operator fun invoke(rawValue:)`.
- **`#selector(name)`** is `Selector("name")` (Foundation); target/action finds the method by name (the part before the first colon) on the target, private ones included, with zero or one parameter: `button.addTarget(this, action = Selector("tapped"), `for` = UIControl.Event.touchUpInside)`.
- **`inout` colour components**: `color.getRed(&r, green: &g, blue: &b, alpha: &a)` is `color.rgba` (`red`, `green`, `blue`, `alpha`); `color.getWhite(&w, alpha: &a)` is `color.white` (`white`, `alpha`). Null where Swift returns false.
- **Implicitly unwrapped properties** of UIKit (`tintColor: UIColor!`) are nullable in Kotlin (`UIColor?`) but never null when read.
- **Struct write-through**: `view.frame.origin.y = 3`, `view.center.x += 1`, `layer.shadowOffset.height = 2`, `view.layoutMargins.left = 0` work as in Swift: a struct-valued property returns a copy bound to its owner, and changing it sets the property again.
- **A trailing closure** goes to the last parameter in Kotlin. Where a Swift trailing closure is not the last parameter (`UIView.animate(withDuration: 0.2) { ... }` has a defaulted `completion` after `animations`) there is an overload that ends at the closure, so the Kotlin reads the same: `UIView.animate(withDuration = 0.2) { ... }`, `UIView.animate(withDuration = 0.25, delay = 0.0, options = UIView.AnimationOptions(UIView.AnimationOptions.curveEaseIn)) { ... }`. With both closures, name them: `animations = { ... }, completion = { _ -> ... }`.
- **Labels that are Kotlin keywords** are backticked: ``touch.location(`in` = view)``, ``pan.translation(`in` = view)``, ``control.sendActions(`for` = UIControl.Event.touchUpInside)``.
- **Protocols constrained to a class** (`protocol P: UIView`) extend `UIViewProtocol`; `p.uiView` is the view itself.
- **`deinit`** is `override fun deinit()`. A controller gets it once: when it has left the screen for good, or, one UIKit never let go of (made and dropped without being shown), when the collector finds it unreachable (on the main queue).
- **`weak var`** whose becoming nil matters is `var x: T? by weak()` (`weak var x = y` is `var x by weak(y)`), Foundation's `WeakReference` delegate; a read of one still set collects first under a test host, and in an app only for a view out of every window or a controller off screen, once per main-loop turn. A delegate or back reference stays a plain nullable `var`.
- **`#available(iOS 16, *)`** is `available(iOS = 16.0)` (Foundation). This module follows the API of iOS 17, so that is true up to 17.0: code written for an older iPhone as well takes the newer path here.
- **AVFoundation's names** (`import AVFoundation`): a capture session over CameraX and ZXing, so a file that reads codes with the camera is the Swift's line by line. `AVCaptureDevice.default(for:)` and `default(_:for:position:)` (null on a phone with no such camera), `authorizationStatus(for:)` and `requestAccess(for:completionHandler:)` (Android's camera permission: anything not granted is `.notDetermined`, since only asking tells a refusal for good from a first time; the handler is called on the main queue), `AVCaptureDeviceInput`, `AVCaptureSession` (`inputs`, `canAddInput`, `addInput`, `addOutput`, `beginConfiguration`, `startRunning` and `stopRunning`, which wait for the camera and belong off the main queue, `isRunning`, `runtimeErrorNotification`), `AVCaptureMetadataOutput` with its delegate (`availableMetadataObjectTypes` once it is in a session with a camera, `metadataObjectTypes`, `setMetadataObjectsDelegate(_:queue:)`), `AVMetadataMachineReadableCodeObject` (`stringValue`, `type`) and `AVCaptureVideoPreviewLayer` (`session`, `videoGravity`, `connection`, `transformedMetadataObject(for:)`). The preview is a layer, as on iOS: added to a view's layer, it puts the camera's picture in that view, under its subviews. A frame is read as the preview shows it, upright, so a code's `bounds` (a share of the picture, 0 to 1) become the layer's points through `transformedMetadataObject(for:)`. QR, Interleaved 2 of 5 (`interleaved2of5`, `itf14`), Code 128, Code 39, Codabar and EAN-13 are read; a barcode asks for frames up to 2560 x 1440, a QR code alone for 1280 x 720. The camera closes while the app is in the background and opens again when it comes back. The app's manifest declares `android.permission.CAMERA`.
- **`ProcessInfo.processInfo.environment`** is the process's environment variables.
- **`String.Encoding`**: `text.data(using: .utf8)` is `text.data(using = String.Encoding.utf8)` (`utf8`, `ascii`, `isoLatin1`, `utf16`); null when the encoding cannot write the text.
- **`UInt8`** is `UByte` (`let limit: UInt8 = 224` is `val limit: UInt8 = 224u`), and `pointer.assumingMemoryBound(to: UInt8.self)` is `pointer.assumingMemoryBound(to = UInt8::class)`, read with `pixels[index]`. A gray bitmap context (`CGColorSpaceCreateDeviceGray()`, no data, `bytesPerRow: width`) gives one byte of brightness per pixel in `context.data`; `context.draw(image, in:)` draws a `CGImage` (`UIImage.cgImage`, for a bitmap image).
- **`.infinity` for a `Float`** (`CABasicAnimation.repeatCount`) is `Float.infinity` (Foundation).
- **WebKit's names** (`import WebKit`): `WKWebView(frame:configuration:)`, `loadHTMLString(_:baseURL:)`, `evaluateJavaScript`, `scrollView.bounces`, `WKWebViewConfiguration` with its `websiteDataStore` (`WKWebsiteDataStore.default()`, `.nonPersistent()`) and `userContentController`, `WKScriptMessageHandler` and `WKScriptMessage`, over Android's `WebView`. A page talks to the app as on iOS, `window.webkit.messageHandlers.<name>.postMessage(body)`: `loadHTMLString` writes those names at the top of the page, over a JavaScript interface per handler, and the handler is called on the main queue. `WKNavigationDelegate`'s two failures share a base name and their parameter types, so they are `webViewDidFailWithError` and `webViewDidFailProvisionalNavigationWithError`; only the page itself failing to load is reported. Android keeps cookies and web storage for the whole app: a web view with a non-persistent store clears both when it is made and when it leaves the screen. A web view that left the screen and was not put back in the same turn is destroyed and loads nothing more. With the keyboard up the page ends above it.

## For the authors of views in this module

- A view that shows a native Android view installs it with `widget.installNativeView(view)`: it fills the bounds, under the subviews and the layer's sublayers. `widget.forwardsTouchesToNativeView` (default true) sends it the touches that hit the view; `installNativeView(view, isAccessible = true)` leaves it to TalkBack.
- Its size for Auto Layout: override `intrinsicContentSize` (`widget.nativeSizeThatFits(size)` measures the native view in points) and `sizeThatFits(_:)`; call `invalidateIntrinsicContentSize()` when the content changes.
- Tint: override `tintColorDidChange()` (called when the inherited `tintColor` changes); state: override `isEnabled`/`isHighlighted`/`isSelected` and call `super`; report changes with `sendActions(for = .valueChanged / .editingChanged)`.
- Images: `image.draw(canvas, dst, tintColor)` draws in pixels; `image.isTemplate` says whether the tint colours it. Fonts: `font.typeface`, size `font.pixelSize` px (sp: it follows the system's font size); a view that keeps what it measured of a text drops it in `textMetricsDidChange()`.
- A view controller sets `view.owningController` (next responder) and `willLayoutSubviews`/`didLayoutSubviews` (its layout callbacks); a window sets its root's insets with `UIViewLayout.setSafeAreaInsets(root, insets)`.
- A child controller appears and disappears when its view enters or leaves the window (`UIView` tells the owning controller); a container that runs its own transitions overrides `managesChildAppearance` (as `UINavigationController` does).
- The keyboard has one owner, `UIKit.android.Keyboard`: the Activity's IME insets and `InputViewPresenter` (a responder's `inputView`) both move it, so `keyboardLayoutGuide` and the keyboard notifications are the same for both.
- A presentation that dims the screen (`dimsPresenter`, a sheet) sets the presenter's view to `tintAdjustmentMode = .dimmed` until it goes.
- A view that is on or off answers `accessibilityToggleState`, so TalkBack hears a switch that is checked or not; a view TalkBack activates by something other than a control's action, a tap recognizer or the `button` or `link` trait overrides `accessibilityActivate()`.
- A layer that shows a native Android view (the camera's preview) overrides `didMoveToSuperlayer()` and installs the view in the widget of its superlayer's view.
- `UIViewWidget.contentClassNames` lists the Android views that draw what a UIView shows (a label's text, an image view's picture, a field, a picker, a PDF's pages). None but the field is a `TextView` or an `ImageView`, so whatever hides content by view class (a session replay) is given this list. A new view that draws content goes in it.

## Application meta-data

UIKit reads these from the app's manifest (`<application>`, `<meta-data android:name=... android:value=... />`):

- `UIApplicationDelegate`: the app delegate's class name (default `AppDelegate`).
- `UIUserInterfaceStyle`: `Light` or `Dark`, as in Info.plist.
- `CFBundleIconName`: the app icon of the asset catalog this build uses (Xcode's `ASSETCATALOG_COMPILER_APPICON_NAME`). `Bundle.main.infoDictionary["CFBundleIcons"]` then has Info.plist's shape (`CFBundlePrimaryIcon` with `CFBundleIconName` and `CFBundleIconFiles`), and `UIImage(named:)` finds an `.appiconset` by that name.
- The `<queries>` package names stand for Info.plist's `LSApplicationQueriesSchemes` (`Bundle.main.object(forInfoDictionaryKey: "LSApplicationQueriesSchemes")`): the apps the system lets this one ask about, by package instead of by scheme.
- `UIFontScaleAllowed`: `false` keeps text in dp whatever the system's font size (see Text size). Default `true`.
- `UIScreenCaptureAllowed`: `true` lifts the window's screen protection. By default `UIActivity`'s window is secure: `FLAG_SECURE` (no screenshot, recording, cast, nor a non-secure display), no Recents thumbnail (Android 13+), and its content is sensitive for accessibility (Android 14+: only services that declare themselves accessibility tools read it). Declare it only in a debug-only manifest (the app's `Debug/AndroidManifest.xml`), never in a release build. Independently of it, the root widget filters touches that come through another app's window (`filterTouchesWhenObscured`), and `UIScreen.main.isCaptured` still reports an Android 15 recording or a presentation display, so the app's own masking runs too.

## Android's Back

UIKit has no Back. `UIActivity` gives Android's gesture and button a route, asks the app whether it may go, and holds what may not: Back never falls through to what is behind (the sheet a navigation is in, the task).

| What is on show | Back |
|---|---|
| A navigation with something under its top | pops it while its swipe back is enabled (`interactivePopGestureRecognizer`, `interactiveContentPopGestureRecognizer` and the edge pan's delegate); held while they are off |
| A sheet | closes it as a swipe down does: `isModalInPresentation` holds it and its delegate hears `presentationControllerDidAttemptToDismiss` |
| A full screen presentation | held: iOS has no gesture to close it |
| The root | Android's own: the app goes to the background |
| The keyboard, over any of them | goes first |

A screen that needs another answer implements `UIKit.android.UIBackPolicyProvider`. The innermost controller on show that answers anything but `automatic` decides:

```kotlin
class TransferStepsViewController : UIViewController(), UIBackPolicyProvider {

    override fun backPolicy(): UIBackPolicy {
        if (isSending) {
            return UIBackPolicy.hold
        }
        if (stepIndex > 0) {
            return UIBackPolicy.perform { this.showStep(this.stepIndex - 1) }
        }
        return UIBackPolicy.perform { this.askToLeave() }
    }
}
```

- `automatic`: the table above. `hold`: nothing happens. `pop`: the navigation on show pops even with its swipe back off. `perform { }`: the app's own, once for each Back (the previous step, a close that asks first). `system`: the app goes to the background.
- `backPolicy()` is asked when Back starts, again before it is carried out and whenever what is on show changes: it answers for the state now and changes nothing. A policy that starts or stops answering `system` calls `setNeedsBackPolicyUpdate()`, since Android is told before the gesture whether the app takes Back.
- On Android 14+ a pop follows the finger. It is previewed only when it is allowed as the gesture starts, and the route is read again when the finger lifts: a write that began meanwhile puts the screen back.

Moving an app from 0.2.1:

- A pushed screen that turns its swipe back off used to look like the root: Back sent the app to the background, or closed the sheet around it. It is held now. A screen that turns the swipe off for another reason than a write (its own horizontal gesture) and has a back button answers `UIBackPolicy.pop`.
- A write guard turns off both recognizers, or answers `UIBackPolicy.hold`: with only `interactivePopGestureRecognizer` off, the swipe from the content still pops, on iOS 26 as here.
- A full screen flow is still held unless it answers a policy: give each one the previous step or the close its own buttons already do, with the same guards.

## Text size

A font's points are sp: text follows the system's font size, measured, drawn and typed at the same size, on Android's own curve (non-linear from Android 14: large text grows less than small text). Everything else is dp. `UIFont`'s `lineHeight`, `ascender` and `descender` are those of the text as drawn. At the default font size nothing changes. A text that shrinks to fit shrinks from the size it is drawn at. A page of a PDF (`UIGraphicsPDFRenderer`) keeps its text in dp: it is the same on every phone.

A change of the font size or of the display size measures every text again, on show or not (a view in no window, when it enters one). A xib that gives text a fixed height clips it at larger sizes: such a screen needs a height that follows its text (a constraint that lets it grow, a scroll view under it), or the application meta-data `UIFontScaleAllowed` set to `false` until its screens are checked at 130% and 200%.

## TalkBack

- An element says what it is: a `UISwitch` is a switch that is checked or not (its `accessibilityValue` stays UIKit's `"1"` or `"0"`), a control or the `button` trait a button, `staticText` a text, `image` an image, `header` a heading.
- Only what a double tap does something to offers the click: a control, the `button` or `link` trait, an `accessibilityActivate()` override, a tap recognizer on the view or above it, or a row of a table or a collection that selects (the double tap selects it). A view that acts on its own touch handling says so with the `button` trait or the override. A disabled control keeps its role and offers nothing. A text that just reads is not announced as something to activate.
- A text field is Android's own editable node: its `accessibilityLabel` names it, and a secure one is a password.
- What a presentation covers is not there for TalkBack until it goes; its focus moves to the first element presented and comes back to where it was. `UIAccessibility.post(.screenChanged, argument: view)` and `.layoutChanged` move the focus to `view`, or to the first element in it.

## Links and answers from other screens

- A link: `UIScene.ConnectionOptions.urlContexts` (at launch) and `scene(_:openURLContexts:)` (while running) carry the Intent the Activity was started with, as a `UIOpenURLContext`. Its `url` is the Intent's data when it has one; an Intent with no data is `intent:?action=<action>&<name>=<text>...`, its action and its text extras in the order of their names, percent-encoded. The launcher's Intent is no link. `options.sourceApplication` is the package that waits for the Activity's result (`callingPackage`), the only caller Android vouches for: whoever may start the Activity writes the extras, so code that acts on a link checks that package.
- A web link: an Intent that asks to view an `http` or `https` address (an Android App Link, what a universal link is on iOS) is an `NSUserActivity` of type `NSUserActivityTypeBrowsingWeb` with that address as its `webpageURL`, in `UIScene.ConnectionOptions.userActivities` (at launch) and `scene(_:continue:)` (while running), written ``scene(scene, `continue` = userActivity)``. It is never a `UIOpenURLContext`. The app's manifest says which addresses it takes (a `VIEW` filter with `android:autoVerify="true"` on the library's Activity), and whoever may start the Activity writes the address, so code that acts on it reads it as untrusted.
- A link is handed over once, as on iOS: the Intent Android gives again to an Activity it restores (recreated, or started again after the process died) or to a task opened from Recents is not a new link.
- `UIApplication.shared.awaitActivityResult(requestCode) { resultCode, data -> }`: the next `onActivityResult` for that request code, once; what still waits when the Activity is finished is let go. For an SDK that opens its screen through the Activity with a request code of its own (Google Wallet's `pushTokenize`).
- `registerForTraitChanges([UITraitSceneCaptureState.self], action: #selector(name))` is `registerForTraitChanges(listOf(UITraitSceneCaptureState::class), action = Selector("name"))`: the action is sent when `UIScreen.isCaptured` changes, and when `traitOverrides.sceneCaptureState` was set and `updateTraitsIfNeeded()` is called. No other trait is observed.
- `UIApplication.shared.open(URL(string: UIApplication.openSettingsURLString))` shows the app's page in the phone's Settings.

## Security behaviour of the Android side

- `UIPasteboard.setItems(_:options:)` with `.expirationDate` (or `.localOnly`) marks the clip sensitive. The expiry keeps only a random token (the clip's label) and the deadline, in the private preferences `UIKit.UIPasteboard`, never the text. At the deadline, on process start and on return to the foreground, a due clip is cleared: when the clipboard can be read, only if it is still the clip with the token; when it cannot (Android 10+ in the background), without looking. A later write of the app drops the expiry.
- `Data(contentsOf:)`: `file:` reads the file, `http(s):` is one synchronous GET (never on the main thread; no cache; redirects only to https; 15 s / 30 s timeouts; at most 10 MB; a non-2xx throws), plain http only where the network security config allows cleartext; any other scheme throws `URLError.unsupportedURL`.
- `UIActivityViewController`: the share FileProvider serves only `cache/cocoatouch-share/`; each share copies its files into a folder of its own there, deleted when the sheet closes, and the whole folder is emptied when the process starts.

## Tests

`./gradlew :cocoatouch:testDebugUnitTest` runs the JVM tests and, under Robolectric (native graphics, SDK 35), `src/test/java/UIKit/integration/`: the app's real xibs, catalog and fonts (`../Stark`, plus `src/main/assets` and `src/test/resources/testBundle`) as the main bundle, with small owners named like the app's classes (`AppStandIns.kt`, default package). Robolectric keeps one process for every class of the same SDK: statics (`UIApplication.shared`, the launched Activity) outlive a test class, so a test that launches `UIActivity` destroys it at the end. `ActivityTestSupport.kt` has what those tests share: `resetProcess()` before and after each, and Back as Android delivers it (to the callback on the window's dispatcher on Android 14+, through AndroidX's before). Back runs on Android 11, 13, 14 and 15 and text size on 13 and 15, under native graphics; Android 16 needs Java 21 under Robolectric, which the build does not use yet.

## Table, collection and scroll views

- **Protocol methods that share a base name** (Kotlin overloads by parameter types, never by labels): the Kotlin name is the base name plus each label after the first, capitalized; the parameters keep the labels as names. Unique names stay (`numberOfSections(`in`:)`, `scrollViewDidScroll(_:)`, `viewForZooming(`in`:)`).

  | Swift | Kotlin |
  |---|---|
  | `tableView(_:numberOfRowsInSection:)` | `tableViewNumberOfRowsInSection(tableView, numberOfRowsInSection)` |
  | `tableView(_:cellForRowAt:)` | `tableViewCellForRowAt(tableView, cellForRowAt)` |
  | `tableView(_:heightForRowAt:)` | `tableViewHeightForRowAt(tableView, heightForRowAt)` |
  | `tableView(_:heightForHeaderInSection:)` | `tableViewHeightForHeaderInSection(tableView, heightForHeaderInSection)` |
  | `tableView(_:heightForFooterInSection:)` | `tableViewHeightForFooterInSection(tableView, heightForFooterInSection)` |
  | `tableView(_:viewForHeaderInSection:)` | `tableViewViewForHeaderInSection(tableView, viewForHeaderInSection)` |
  | `tableView(_:viewForFooterInSection:)` | `tableViewViewForFooterInSection(tableView, viewForFooterInSection)` |
  | `tableView(_:willDisplay:forRowAt:)` | `tableViewWillDisplayForRowAt(tableView, willDisplay, forRowAt)` |
  | `tableView(_:didEndDisplaying:forRowAt:)` | `tableViewDidEndDisplayingForRowAt(tableView, didEndDisplaying, forRowAt)` |
  | `tableView(_:shouldHighlightRowAt:)` | `tableViewShouldHighlightRowAt(tableView, shouldHighlightRowAt)` |
  | `tableView(_:willSelectRowAt:)` | `tableViewWillSelectRowAt(tableView, willSelectRowAt)` |
  | `tableView(_:didSelectRowAt:)` | `tableViewDidSelectRowAt(tableView, didSelectRowAt)` |
  | `tableView(_:didDeselectRowAt:)` | `tableViewDidDeselectRowAt(tableView, didDeselectRowAt)` |
  | `collectionView(_:numberOfItemsInSection:)` | `collectionViewNumberOfItemsInSection(collectionView, numberOfItemsInSection)` |
  | `collectionView(_:cellForItemAt:)` | `collectionViewCellForItemAt(collectionView, cellForItemAt)` |
  | `collectionView(_:shouldHighlightItemAt:)` | `collectionViewShouldHighlightItemAt(collectionView, shouldHighlightItemAt)` |
  | `collectionView(_:shouldSelectItemAt:)` | `collectionViewShouldSelectItemAt(collectionView, shouldSelectItemAt)` |
  | `collectionView(_:didSelectItemAt:)` | `collectionViewDidSelectItemAt(collectionView, didSelectItemAt)` |
  | `collectionView(_:didDeselectItemAt:)` | `collectionViewDidDeselectItemAt(collectionView, didDeselectItemAt)` |
  | `collectionView(_:willDisplay:forItemAt:)` | `collectionViewWillDisplayForItemAt(collectionView, willDisplay, forItemAt)` |
  | `collectionView(_:didEndDisplaying:forItemAt:)` | `collectionViewDidEndDisplayingForItemAt(collectionView, didEndDisplaying, forItemAt)` |
  | `collectionView(_:layout:sizeForItemAt:)` | `collectionViewLayoutSizeForItemAt(collectionView, layout, sizeForItemAt)` |
  | `collectionView(_:layout:insetForSectionAt:)` | `collectionViewLayoutInsetForSectionAt(collectionView, layout, insetForSectionAt)` |
  | `collectionView(_:layout:minimumLineSpacingForSectionAt:)` | `collectionViewLayoutMinimumLineSpacingForSectionAt(collectionView, layout, minimumLineSpacingForSectionAt)` |
  | `collectionView(_:layout:minimumInteritemSpacingForSectionAt:)` | `collectionViewLayoutMinimumInteritemSpacingForSectionAt(collectionView, layout, minimumInteritemSpacingForSectionAt)` |

- **The same label twice**: `scrollToRow(at:at:animated:)` is `scrollToRow(at = path, atScrollPosition = UITableView.ScrollPosition.top, animated = false)`; `scrollToItem(at:at:animated:)` is `scrollToItem(at = path, atScrollPosition = UICollectionView.ScrollPosition.left, animated = true)`.
- **`delegate`** of a table or collection view is typed `UIScrollViewDelegate?` (a Kotlin property cannot narrow its type in a subclass). `table.delegate?.tableView?(table, didSelectRowAt: path)` is written `table.delegate?.tableViewDidSelectRowAt(table, didSelectRowAt = path)` (an extension that calls it when the delegate is a table delegate).
- **Registering a cell class**: `tableView.register(Cell::class, forCellReuseIdentifier = "x")`; a nib: `tableView.register(UINib(nibName = "X", bundle = null), forCellReuseIdentifier = "x")`.
- **Key-value observing** of `contentOffset`: `scrollView.observe(UIScrollView::contentOffset) { scrollView, change -> }` (Foundation's `observe`; the scroll view posts the change).

### For the authors of views in this module

- A scroll view's content offset is its bounds origin; any origin change posts `contentOffset` KVO, calls `scrollViewDidScroll` and lays the view out again. Its pan is a private `UIPanGestureRecognizer` subclass; a pan perpendicular to the only axis it can scroll does not begin, so a recognizer or scroll view above (a sheet's) gets it.
- `contentSize` follows the constraints to `contentLayoutGuide` at each layout pass when there are any (`LayoutEngine.contentSize(of:)`).
