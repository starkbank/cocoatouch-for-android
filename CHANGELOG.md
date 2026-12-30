# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html):
MAJOR for incompatible API changes, MINOR for backwards-compatible additions and
PATCH for backwards-compatible fixes.

## [Unreleased]

### Added
- `UIKit.android.UIBackPolicyProvider` and `UIBackPolicy` (`automatic`, `pop`, `hold`, `perform { }`, `system`): the controller on show says what Android's Back does, for what UIKit has no gesture for (the previous step of a full screen flow, a close that asks first). `setNeedsBackPolicyUpdate()` when the answer starts or stops being `system`.
- The application meta-data `UIFontScaleAllowed`: `false` keeps text in dp.
- `UIFont.pixelSize`: the size a font's text is drawn at, in pixels, for a view that draws its own.

### Changed
- Text follows the system's font size: a font's points are sp, on Android's own curve (non-linear from Android 14), measured, drawn and typed at the same size; `UIFont`'s metrics are those of the text as drawn, and a change of the font size or of the display size measures every text again. Nothing changes at the default font size. A xib that gives text a fixed height clips it at larger sizes. A page of a PDF (`UIGraphicsPDFRenderer`) keeps its text in dp.
- Back on a pushed screen whose swipe back is off is held. It used to be taken for the root: the app went to the background, or the sheet around the navigation closed.
- TalkBack: a `UISwitch` is a switch that is checked or not, no longer a button that says "1" or "0"; a text that only reads no longer offers a click, and a disabled control offers none. A row of a table or a collection that selects offers the click and is selected by it. A view that acts on its own touch handling offers one with the `button` trait or an `accessibilityActivate()` override.
- `UIAccessibility.post(.screenChanged / .layoutChanged, argument:)` moves TalkBack's focus to the view, or to the first element in it.

### Fixed
- Android's Back is taken as soon as a push or a presentation starts, when a container shows a navigation with no transition and when the stack changes under the same top, so it no longer sends the app to the background in between.
- A pop under the finger (Android 14+) is checked again when the finger lifts and put back when the screen may no longer be left; one Android never ended is put back when the app stops.
- Back closes the keyboard first, an input view included, at the root too.
- A text that shrinks to fit (`adjustsFontSizeToFitWidth`) shrinks until it does.
- What a presentation covers is hidden from TalkBack, whose focus moves into what was presented and back afterwards.
- A link is not handed over again by the Intent of a restored Activity or of a task opened from Recents.
- What waited in `awaitActivityResult` is let go when the Activity is finished.

## [0.2.1] - 2026-12-24

### Fixed
- `JSONEncoder` now writes a property whose `CodingKeys` case has another name (`nameKey("name")` for a property called `name`); it was left out of the JSON.

## [0.2.0] - 2026-12-09

### Added
- `NSUserActivity`, `NSUserActivityTypeBrowsingWeb`, `UIScene.ConnectionOptions.userActivities` and `scene(_:continue:)`: an Intent that asks to view an `http` or `https` address (an Android App Link) reaches the scene delegate as a browsing activity with that address, as a universal link does on iOS.
- `URL.pathComponents`.

### Changed
- An `http` or `https` address the Activity is asked to view is no longer a `UIOpenURLContext` in `urlContexts` and `scene(_:openURLContexts:)`: it is the user activity above.

## [0.1.1] - 2026-12-07

### Fixed
- `Data(contentsOf:)` reads a `data:` address (RFC 2397), as Foundation does, so a QR code the API answers as `data:image/png;base64,...` is shown in place of nothing.

## [0.1.0] - 2026-12-03

First release on Maven Central, as `com.starkbank:cocoatouch`.

It is a new library under the same name: Apple's UIKit and Foundation API in Kotlin, over Android views, so an iOS app's Swift files translate to Kotlin line by line and its screens are the `.xib` files Xcode saved. Nothing written for the previous module compiles against it: the packages `com.starkbank.cocoatouch.*`, the screens in Android layout XML, `UIStoryboard` as the launch Activity and `@IBOutlet(R.id.x)` are gone.

### Added
- The packages `Foundation`, `UIKit`, `AVFoundation`, `WebKit`, `PDFKit` and `UniformTypeIdentifiers`, with Apple's names, labels, nesting and defaults for every type and member the Stark Bank app uses, and nothing beyond that.
- `UINib`: an Apple `.xib` is parsed on the phone and its objects, constraints, outlets and actions are built; outlets and actions are connected by name.
- Auto Layout for the constraints of a xib and the ones made in code, solved by a Cassowary solver.
- The main bundle over the APK's assets: the xibs, `Assets.xcassets` and `Fonts/`, listed by the asset `Bundle.index`.
- One Activity, `UIKit.android.UIActivity`, declared by the library's manifest as the launcher: it makes the app delegate and runs UIKit's launch, and turns Android's lifecycle, insets, keyboard and back gesture into UIKit's.
- Stand-ins for the SF Symbols an app names, drawn from Google's Material Symbols.

### Requirements
- `minSdk` 26; built with `compileSdk` 36, Kotlin 2.2.21 and JDK 17.
- What an app brings (its app delegate, a theme with no action bar, the main bundle and classes with no `package` line) is in the README.

### Known limits
- Storyboards are not read: a screen comes from a `.xib` file or from code.
- A UIKit or Foundation member the Stark Bank app does not use may be missing (`UIViewController.title`, for one).
