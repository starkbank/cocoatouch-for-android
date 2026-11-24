package UIKit

import Foundation.*


// A link the scene is asked to open: in UIScene.ConnectionOptions.urlContexts when it launched the
// app, in scene(_:openURLContexts:) when the app was already running. On Android it is the Intent
// the Activity was started with (UIKit.android.UIActivity says how an Intent becomes a URL).
class UIOpenURLContext internal constructor(
    val url: URL,
    val options: UIScene.OpenURLOptions
)
