
# CocoaTouch for Android (Kotlin version)

Apple's UIKit and Foundation API in Kotlin, over Android views. An iOS app's Swift files translate to Kotlin line by line, and its screens are the same `.xib` files Xcode saved: nothing is drawn again for Android.

If you are here, we will assume:

  - You are an iOS Developer
  - You like CocoaTouch
  - You have an iOS app and need the same app on Android
  - You don't want to write and design every screen twice
  - You prefer Kotlin over Java


### 1. What using it looks like

Each example is the Swift of the iOS app, then the Kotlin written for Android. The differences are the language's, never the API's.

#### 1.1 A screen

`CounterViewController.xib` is made in Xcode's Interface Builder: a label, an Add button and a Reset button, wired to the outlets and actions below. The same file goes into both apps.

CounterViewController.swift

```swift
import UIKit


final class CounterViewController: UIViewController {

    @IBOutlet private weak var countLabel: UILabel!
    @IBOutlet private weak var resetButton: UIButton!

    var count = 0

    override func viewDidLoad() {
        super.viewDidLoad()
        resetButton.layer.cornerRadius = 12
        showCount()
    }

    @IBAction private func add() {
        count += 1
        showCount()
    }

    @IBAction private func reset() {
        count = 0
        showCount()
    }

    private func showCount() {
        countLabel.text = "\(count) taps"
        resetButton.isHidden = count == 0
    }
}
```

CounterViewController.kt

```kotlin
import Foundation.*
import UIKit.*


class CounterViewController : UIViewController() {

    @IBOutlet private lateinit var countLabel: UILabel
    @IBOutlet private lateinit var resetButton: UIButton

    var count = 0

    override fun viewDidLoad() {
        super.viewDidLoad()
        resetButton.layer.cornerRadius = 12.0
        showCount()
    }

    @IBAction private fun add() {
        count += 1
        showCount()
    }

    @IBAction private fun reset() {
        count = 0
        showCount()
    }

    private fun showCount() {
        countLabel.text = "${count} taps"
        resetButton.isHidden = count == 0
    }
}
```

`CounterViewController()` loads the xib named after its class, as on iOS, and connects the outlets and the actions by name. There is no layout XML, no `findViewById` and no listener to write.

#### 1.2 A table, and passing data to the next screen

The table is made in code and placed with Auto Layout; its cell comes from `FruitTableViewCell.xib`.

FruitsViewController.swift

```swift
import UIKit


final class FruitTableViewCell: UITableViewCell {

    @IBOutlet private weak var nameLabel: UILabel!

    func show(fruit: String) {
        nameLabel.text = fruit
    }
}


final class FruitsViewController: UIViewController, UITableViewDataSource, UITableViewDelegate {

    private let tableView = UITableView()
    private let fruits = ["Apple", "Banana", "Cherry"]

    override func viewDidLoad() {
        super.viewDidLoad()
        tableView.register(UINib(nibName: "FruitTableViewCell", bundle: nil), forCellReuseIdentifier: "FruitTableViewCell")
        tableView.dataSource = self
        tableView.delegate = self
        tableView.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(tableView)
        NSLayoutConstraint.activate([
            tableView.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor),
            tableView.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            tableView.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            tableView.trailingAnchor.constraint(equalTo: view.trailingAnchor)
        ])
    }

    func tableView(_ tableView: UITableView, numberOfRowsInSection section: Int) -> Int {
        return fruits.count
    }

    func tableView(_ tableView: UITableView, cellForRowAt indexPath: IndexPath) -> UITableViewCell {
        let cell = tableView.dequeueReusableCell(withIdentifier: "FruitTableViewCell", for: indexPath) as! FruitTableViewCell
        cell.show(fruit: fruits[indexPath.row])
        return cell
    }

    func tableView(_ tableView: UITableView, didSelectRowAt indexPath: IndexPath) {
        tableView.deselectRow(at: indexPath, animated: true)
        let page = CounterViewController()
        page.count = indexPath.row
        navigationController?.pushViewController(page, animated: true)
    }
}
```

FruitsViewController.kt

```kotlin
import Foundation.*
import UIKit.*


class FruitTableViewCell : UITableViewCell() {

    @IBOutlet private lateinit var nameLabel: UILabel

    fun show(fruit: String) {
        nameLabel.text = fruit
    }
}


class FruitsViewController : UIViewController(), UITableViewDataSource, UITableViewDelegate {

    private val tableView = UITableView()
    private val fruits = listOf("Apple", "Banana", "Cherry")

    override fun viewDidLoad() {
        super.viewDidLoad()
        tableView.register(UINib(nibName = "FruitTableViewCell", bundle = null), forCellReuseIdentifier = "FruitTableViewCell")
        tableView.dataSource = this
        tableView.delegate = this
        tableView.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(tableView)
        NSLayoutConstraint.activate(listOf(
            tableView.topAnchor.constraint(equalTo = view.safeAreaLayoutGuide.topAnchor),
            tableView.bottomAnchor.constraint(equalTo = view.bottomAnchor),
            tableView.leadingAnchor.constraint(equalTo = view.leadingAnchor),
            tableView.trailingAnchor.constraint(equalTo = view.trailingAnchor)
        ))
    }

    override fun tableViewNumberOfRowsInSection(tableView: UITableView, numberOfRowsInSection: Int): Int {
        return fruits.count
    }

    override fun tableViewCellForRowAt(tableView: UITableView, cellForRowAt: IndexPath): UITableViewCell {
        val cell = tableView.dequeueReusableCell(withIdentifier = "FruitTableViewCell", `for` = cellForRowAt) as FruitTableViewCell
        cell.show(fruit = fruits[cellForRowAt.row])
        return cell
    }

    override fun tableViewDidSelectRowAt(tableView: UITableView, didSelectRowAt: IndexPath) {
        tableView.deselectRow(at = didSelectRowAt, animated = true)
        val page = CounterViewController()
        page.count = didSelectRowAt.row
        navigationController?.pushViewController(page, animated = true)
    }
}
```

The last three lines are the whole of passing data to a screen: make it, fill it, push it. No Intent, no Bundle, no Parcelable.

Two things to notice. A Kotlin parameter has the name of the Swift argument label, so a call reads the same (``dequeueReusableCell(withIdentifier = "FruitTableViewCell", `for` = cellForRowAt)``; a label that is a Kotlin keyword goes in backticks). And Kotlin tells overloads apart by their types, never by their labels, so the methods Swift names `tableView(_:...)` carry the label in the name: `tableViewNumberOfRowsInSection`, `tableViewCellForRowAt`, `tableViewDidSelectRowAt`.

#### 1.3 A sheet

```swift
let page = CounterViewController()
page.count = 3
page.modalPresentationStyle = .pageSheet
page.sheetPresentationController?.detents = [.medium(), .large()]
present(page, animated: true)
```

```kotlin
val page = CounterViewController()
page.count = 3
page.modalPresentationStyle = UIModalPresentationStyle.pageSheet
page.sheetPresentationController?.detents = listOf(UISheetPresentationController.Detent.medium(), UISheetPresentationController.Detent.large())
present(page, animated = true)
```

Where Swift infers the type of `.pageSheet`, Kotlin writes it in full.

#### 1.4 Foundation

```swift
import Foundation


struct Fruit: Decodable {
    let name: String
    let price: Int
}


func loadFruits(callback: @escaping ([Fruit]) -> Void) {
    let url = URL(string: "https://example.com/fruits")!
    URLSession.shared.dataTask(with: url) { data, _, _ in
        let fruits = (try? JSONDecoder().decode([Fruit].self, from: data ?? Data())) ?? []
        DispatchQueue.main.async {
            callback(fruits)
        }
    }.resume()
}
```

```kotlin
import Foundation.*


data class Fruit(
    val name: String,
    val price: Long
) : Decodable


fun loadFruits(callback: (List<Fruit>) -> Unit) {
    val url = URL(string = "https://example.com/fruits")!!
    URLSession.shared.dataTask(with = url) { data, _, _ ->
        val fruits = tryOrNull { JSONDecoder().decode(ListOf(Fruit::class), from = data ?: Data()) } ?: listOf()
        DispatchQueue.main.async {
            callback(fruits)
        }
    }.resume()
}
```

A `struct` is a `data class`, `[Fruit].self` is `ListOf(Fruit::class)`, `try?` is `tryOrNull { }`. Swift's `Int` has 64 bits, so a number that may pass two billion is a `Long` in Kotlin.

#### 1.5 The app's start

```swift
import UIKit


@main
final class AppDelegate: UIResponder, UIApplicationDelegate, UIWindowSceneDelegate {

    var window: UIWindow?

    func application(_ application: UIApplication, configurationForConnecting connectingSceneSession: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        configuration.delegateClass = AppDelegate.self
        return configuration
    }

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else {
            return
        }
        let window = UIWindow(windowScene: windowScene)
        window.rootViewController = UINavigationController(rootViewController: FruitsViewController())
        window.makeKeyAndVisible()
        self.window = window
    }
}
```

```kotlin
import Foundation.*
import UIKit.*


class AppDelegate : UIResponder(), UIApplicationDelegate, UIWindowSceneDelegate {

    var window: UIWindow? = null

    override fun application(application: UIApplication, configurationForConnecting: UISceneSession, options: UIScene.ConnectionOptions): UISceneConfiguration {
        val configuration = UISceneConfiguration(name = null, sessionRole = configurationForConnecting.role)
        configuration.delegateClass = AppDelegate::class
        return configuration
    }

    override fun scene(scene: UIScene, willConnectTo: UISceneSession, options: UIScene.ConnectionOptions) {
        val windowScene = scene as? UIWindowScene ?: return
        val window = UIWindow(windowScene = windowScene)
        window.rootViewController = UINavigationController(rootViewController = FruitsViewController())
        window.makeKeyAndVisible()
        this.window = window
    }
}
```

There is no Activity to write. The library's manifest declares the one Activity of the app (`UIKit.android.UIActivity`) as its launcher; it makes the app delegate and runs UIKit's launch.

Every Kotlin form for what Swift has and Kotlin lacks (option sets, failable initialisers, `#selector`, `weak var`, `#available`, trailing closures) is in [cocoatouch/README.md](cocoatouch/README.md).


### 2. How it works?

- **One Activity.** A view controller is a plain object, not a Fragment: it is made with its constructor and handed whatever it needs. UIKit owns the lifecycle (`viewDidLoad`, the appearance callbacks, `present` and `dismiss`, sheets with detents, navigation stacks).
- **A `UIView` owns one Android view** and draws what its `CALayer` says. Every number is in points; one point is one dp.
- **The xib is read as it is.** `UINib` parses Xcode's file on the phone and builds its objects, constraints, outlets and actions.
- **Layout is Auto Layout**, solved by a Cassowary solver: the constraints of the xib and the ones made in code.
- **`Bundle.main` is the APK's assets**: the xibs, `Assets.xcassets` (images and colours by name) and `Fonts/` (fonts by their PostScript name).
- **The system is turned into UIKit's.** The back gesture pops or dismisses what a swipe would on iOS, the window insets are `safeAreaInsets`, the keyboard is `keyboardLayoutGuide` and the keyboard notifications, `DispatchQueue.main` is the main looper.

The packages are `Foundation`, `UIKit`, `AVFoundation`, `WebKit`, `PDFKit` and `UniformTypeIdentifiers`, capitalised on purpose so a file writes `import UIKit.*`. How the library is built: [cocoatouch/ARCHITECTURE.md](cocoatouch/ARCHITECTURE.md).


### 3. Limitations

The library has what the Stark Bank app uses: every type and member that app calls, with Apple's names, labels, defaults and behaviour, and nothing beyond that. What an app needs and the library lacks (`UIViewController.title`, for one) is added with Apple's name.

Storyboards are not read: a screen comes from a `.xib` file or from code.


### 4. Installation and Configure Project

4.1 Add the dependency (Maven Central):

```groovy
implementation 'com.starkbank:cocoatouch:0.1.1'
```

The module is built with `minSdk` 26, `compileSdk` 36, Kotlin 2.2.21 and JDK 17.

4.2 What the app brings:

- **The app delegate.** A class named `AppDelegate`, or the class named by the application meta-data `UIApplicationDelegate` in the manifest. No Activity is declared.
- **A theme with no action bar** on the `<application>` (one that descends from `Theme.AppCompat.Light.NoActionBar`): the Activity takes the application's theme.
- **The main bundle.** The build puts the iOS resources in the APK's assets as they are (every `.xib`, `Assets.xcassets`, `Fonts/`), with a text asset named `Bundle.index` that lists each file, one relative path per line. A file is then found by its name, wherever its folder.
- **Classes with no `package` line.** A class named in a xib (the File's Owner, a custom view, a cell) is looked up by its name alone, as Swift's are in the app's module, and then in `UIKit`.


### 5. How we created it?

- Take what the iOS app uses of UIKit and Foundation
- Write it in Kotlin with Apple's names, labels and behaviour, over Android views
- Read the xib and solve its constraints on the phone, so no screen is drawn twice
- Translate the app's Swift files line by line

### 6. Enjoy

You can contact us here or just send an email to: developers@starkbank.com

### 7. License

MIT, see [LICENSE](LICENSE).
