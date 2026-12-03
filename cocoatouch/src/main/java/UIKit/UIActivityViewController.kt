package UIKit

import Foundation.*
import UIKit.android.ShareSheet


// The system share sheet. Presented, it stands for Android's chooser (Intent.ACTION_SEND): it is
// presentedViewController while the chooser is up and is dismissed when the person comes back,
// then completionWithItemsHandler is called. Items: String (text), URL (a file is shared as a file,
// any other address as text) and Data (shared as a file). Android does not say whether the person
// shared or cancelled: `completed` is true when an app was chosen (Android 5.1+ tells which), with
// its package as the activity type.
open class UIActivityViewController : UIViewController {

    constructor(activityItems: List<Any>, applicationActivities: List<UIActivity>?) : super(nibName = null, bundle = null) {
        this.activityItems = activityItems.toList()
        this.applicationActivities = applicationActivities
        modalPresentationStyle = UIModalPresentationStyle.overFullScreen
    }

    val activityItems: List<Any>

    val applicationActivities: List<UIActivity>?

    var excludedActivityTypes: List<UIActivity.ActivityType>? = null

    var completionWithItemsHandler: ((UIActivity.ActivityType?, Boolean, List<Any>?, Error?) -> Unit)? = null

    // Nothing of its own is drawn: the chooser is Android's.
    override fun loadView() {
        val clear = UIView(frame = UIScreen.main.bounds)
        clear.backgroundColor = UIColor.clear
        clear.isUserInteractionEnabled = false
        view = clear
    }

    override fun viewDidAppear(animated: Boolean) {
        super.viewDidAppear(animated)
        if (isSharing) {
            return
        }
        isSharing = ShareSheet.share(items = activityItems) { chosenPackage ->
            finish(chosenPackage)
        }
        // With no Activity (a test) nothing opens: the sheet stays presented, as on iOS until the
        // person acts.
    }

    private var isSharing = false

    private fun finish(chosenPackage: String?) {
        isSharing = false
        val handler = completionWithItemsHandler
        val type = chosenPackage?.let { UIActivity.ActivityType(it) }
        if (presentingStorage == null) {
            handler?.invoke(type, chosenPackage != null, null, null)
            return
        }
        dismiss(animated = false) {
            handler?.invoke(type, chosenPackage != null, null, null)
        }
    }
}
