# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html):
MAJOR for incompatible API changes, MINOR for backwards-compatible additions and
PATCH for backwards-compatible fixes.

## [Unreleased]

## [0.3.0] - 2026-12-24

### Added
- `UIImage.withAlignmentRectInsets(_:)`.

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
