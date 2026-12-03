package UIKit

import Foundation.*


// Both methods are optional in UIKit.
interface UIDocumentPickerDelegate {

    fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAt: List<URL>) {}

    fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {}
}
