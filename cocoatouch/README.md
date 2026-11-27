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
- **Vision's names** (`import Vision`): `VNBarcodeSymbology` lives in the `Vision` package, so the app's scanner util and its tests `import Vision.*`; nothing here reads barcodes.
- **`.infinity` for a `Float`** (`CABasicAnimation.repeatCount`) is `Float.infinity` (Foundation).
- **WebKit's names** (`import WebKit`): `WKWebView(frame:configuration:)`, `loadHTMLString(_:baseURL:)`, `evaluateJavaScript`, `scrollView.bounces`, `WKWebViewConfiguration` with its `websiteDataStore` (`WKWebsiteDataStore.default()`, `.nonPersistent()`) and `userContentController`, `WKScriptMessageHandler` and `WKScriptMessage`, over Android's `WebView`. A page talks to the app as on iOS, `window.webkit.messageHandlers.<name>.postMessage(body)`: `loadHTMLString` writes those names at the top of the page, over a JavaScript interface per handler, and the handler is called on the main queue. `WKNavigationDelegate`'s two failures share a base name and their parameter types, so they are `webViewDidFailWithError` and `webViewDidFailProvisionalNavigationWithError`; only the page itself failing to load is reported. Android keeps cookies and web storage for the whole app: a web view with a non-persistent store clears both when it is made and when it leaves the screen. A web view that left the screen and was not put back in the same turn is destroyed and loads nothing more. With the keyboard up the page ends above it.

## For the authors of views in this module

- A view that shows a native Android view installs it with `widget.installNativeView(view)`: it fills the bounds, under the subviews and the layer's sublayers. `widget.forwardsTouchesToNativeView` (default true) sends it the touches that hit the view; `installNativeView(view, isAccessible = true)` leaves it to TalkBack.
- Its size for Auto Layout: override `intrinsicContentSize` (`widget.nativeSizeThatFits(size)` measures the native view in points) and `sizeThatFits(_:)`; call `invalidateIntrinsicContentSize()` when the content changes.
- Tint: override `tintColorDidChange()` (called when the inherited `tintColor` changes); state: override `isEnabled`/`isHighlighted`/`isSelected` and call `super`; report changes with `sendActions(for = .valueChanged / .editingChanged)`.
- Images: `image.draw(canvas, dst, tintColor)` draws in pixels; `image.isTemplate` says whether the tint colours it. Fonts: `font.typeface`, size `font.pointSize * UIScreen.main.scale` px.
- A view controller sets `view.owningController` (next responder) and `willLayoutSubviews`/`didLayoutSubviews` (its layout callbacks); a window sets its root's insets with `UIViewLayout.setSafeAreaInsets(root, insets)`.
- A child controller appears and disappears when its view enters or leaves the window (`UIView` tells the owning controller); a container that runs its own transitions overrides `managesChildAppearance` (as `UINavigationController` does).
- The keyboard has one owner, `UIKit.android.Keyboard`: the Activity's IME insets and `InputViewPresenter` (a responder's `inputView`) both move it, so `keyboardLayoutGuide` and the keyboard notifications are the same for both.
- A presentation that dims the screen (`dimsPresenter`, a sheet) sets the presenter's view to `tintAdjustmentMode = .dimmed` until it goes.

## Application meta-data

UIKit reads these from the app's manifest (`<application>`, `<meta-data android:name=... android:value=... />`):

- `UIApplicationDelegate`: the app delegate's class name (default `AppDelegate`).
- `UIUserInterfaceStyle`: `Light` or `Dark`, as in Info.plist.
- The `<queries>` package names stand for Info.plist's `LSApplicationQueriesSchemes` (`Bundle.main.object(forInfoDictionaryKey: "LSApplicationQueriesSchemes")`): the apps the system lets this one ask about, by package instead of by scheme.
- `UIScreenCaptureAllowed`: `true` lifts the window's screen protection. By default `UIActivity`'s window is secure: `FLAG_SECURE` (no screenshot, recording, cast, nor a non-secure display), no Recents thumbnail (Android 13+), and its content is sensitive for accessibility (Android 14+: only services that declare themselves accessibility tools read it). Declare it only in a debug-only manifest (the app's `Debug/AndroidManifest.xml`), never in a release build. Independently of it, the root widget filters touches that come through another app's window (`filterTouchesWhenObscured`), and `UIScreen.main.isCaptured` still reports an Android 15 recording or a presentation display, so the app's own masking runs too.

## Links and answers from other screens

- A link: `UIScene.ConnectionOptions.urlContexts` (at launch) and `scene(_:openURLContexts:)` (while running) carry the Intent the Activity was started with, as a `UIOpenURLContext`. Its `url` is the Intent's data when it has one; an Intent with no data is `intent:?action=<action>&<name>=<text>...`, its action and its text extras in the order of their names, percent-encoded. The launcher's Intent is no link. `options.sourceApplication` is the package that waits for the Activity's result (`callingPackage`), the only caller Android vouches for: whoever may start the Activity writes the extras, so code that acts on a link checks that package.
- `UIApplication.shared.awaitActivityResult(requestCode) { resultCode, data -> }`: the next `onActivityResult` for that request code, once. For an SDK that opens its screen through the Activity with a request code of its own (Google Wallet's `pushTokenize`).
- `registerForTraitChanges([UITraitSceneCaptureState.self], action: #selector(name))` is `registerForTraitChanges(listOf(UITraitSceneCaptureState::class), action = Selector("name"))`: the action is sent when `UIScreen.isCaptured` changes. No other trait is observed.

## Security behaviour of the Android side

- `UIPasteboard.setItems(_:options:)` with `.expirationDate` (or `.localOnly`) marks the clip sensitive. The expiry keeps only a random token (the clip's label) and the deadline, in the private preferences `UIKit.UIPasteboard`, never the text. At the deadline, on process start and on return to the foreground, a due clip is cleared: when the clipboard can be read, only if it is still the clip with the token; when it cannot (Android 10+ in the background), without looking. A later write of the app drops the expiry.
- `Data(contentsOf:)`: `file:` reads the file, `http(s):` is one synchronous GET (never on the main thread; no cache; redirects only to https; 15 s / 30 s timeouts; at most 10 MB; a non-2xx throws), plain http only where the network security config allows cleartext; any other scheme throws `URLError.unsupportedURL`.
- `UIActivityViewController`: the share FileProvider serves only `cache/cocoatouch-share/`; each share copies its files into a folder of its own there, deleted when the sheet closes, and the whole folder is emptied when the process starts.

## Tests

`./gradlew :cocoatouch:testDebugUnitTest` runs the JVM tests and, under Robolectric (native graphics, SDK 35), `src/test/java/UIKit/integration/`: the app's real xibs, catalog and fonts (`../Stark`, plus `src/main/assets` and `src/test/resources/testBundle`) as the main bundle, with small owners named like the app's classes (`AppStandIns.kt`, default package). Robolectric keeps one process for every class of the same SDK: statics (`UIApplication.shared`, the launched Activity) outlive a test class, so a test that launches `UIActivity` destroys it at the end.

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
