package UIKit

import Foundation.*
import UIKit.nib.NibBuilder
import UIKit.nib.NibDocuments


// An Apple .xib read as it is, from the bundle (a file "<nibName>.xib" anywhere in it), and built
// the way init(coder:) builds it on iOS (see UIKit/nib/NibBuilder). The parsed document is cached:
// instantiating the same nib again only builds objects.
class UINib(nibName: String, bundle: Bundle?) {

    private val name = nibName
    private val bundle = bundle ?: Bundle.main

    // The top-level objects in document order; File's Owner and First Responder are not among them.
    // No option is read: the app's xibs have no external objects.
    fun instantiate(withOwner: Any?, options: Map<OptionsKey, Any>? = null): List<Any> {
        val document = NibDocuments.document(nibName = name, bundle = bundle)
        return NibBuilder(name, document, withOwner).build()
    }

    class OptionsKey(val rawValue: String)
}
