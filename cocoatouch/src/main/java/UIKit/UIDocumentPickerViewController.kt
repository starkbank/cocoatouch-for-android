package UIKit

import Foundation.*
import UIKit.android.DocumentExporter


// The Files picker that exports: presented, it stands for Android's Storage Access Framework
// (one file: ACTION_CREATE_DOCUMENT, the person names it and picks the folder; several:
// ACTION_OPEN_DOCUMENT_TREE, the person picks the folder). It is presentedViewController while the
// system screen is up and dismisses itself when the person comes back, then the delegate hears the
// documents written (content: URLs) or the cancel. asCopy false moves the files, as UIKit's export.
open class UIDocumentPickerViewController : UIViewController {

    constructor(forExporting: List<URL>, asCopy: Boolean = false) : super(nibName = null, bundle = null) {
        this.urls = forExporting.toList()
        this.asCopy = asCopy
        modalPresentationStyle = UIModalPresentationStyle.overFullScreen
    }

    private val urls: List<URL>
    private val asCopy: Boolean

    var delegate: UIDocumentPickerDelegate? = null

    // Where the picker opens. Android starts only at a document it already granted (a content: URL);
    // a folder of the app's own sandbox (file:) is not one, so the system's own start is kept then.
    var directoryURL: URL? = null

    // Nothing of its own is drawn: the picker is Android's.
    override fun loadView() {
        val clear = UIView(frame = UIScreen.main.bounds)
        clear.backgroundColor = UIColor.clear
        clear.isUserInteractionEnabled = false
        view = clear
    }

    override fun viewDidAppear(animated: Boolean) {
        super.viewDidAppear(animated)
        if (isExporting) {
            return
        }
        isExporting = DocumentExporter.export(urls = urls, asCopy = asCopy, directoryURL = directoryURL) { written ->
            finish(written)
        }
        // With no Activity (a test) nothing opens: the picker stays presented, as on iOS until the
        // person acts.
    }

    private var isExporting = false

    // written is null when the person cancelled (or nothing could be written).
    private fun finish(written: List<URL>?) {
        isExporting = false
        val tell = {
            if (written == null) {
                delegate?.documentPickerWasCancelled(this)
            } else {
                delegate?.documentPicker(this, didPickDocumentsAt = written)
            }
        }
        if (presentingStorage == null) {
            tell()
            return
        }
        dismiss(animated = false) {
            tell()
        }
    }
}
