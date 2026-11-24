package UIKit.nib

import Foundation.*
import java.util.concurrent.ConcurrentHashMap


// Parsed xibs, one per nib name and bundle: a nib is parsed once and its immutable tree shared by
// every instantiation (a table's cells, a component placed many times).
internal object NibDocuments {

    private val documents = ConcurrentHashMap<Pair<Bundle, String>, NibElement>()

    fun document(nibName: String, bundle: Bundle): NibElement {
        val key = Pair(bundle, nibName)
        val cached = documents[key]
        if (cached != null) {
            return cached
        }
        val parsed = NibXmlReader.read(read(nibName, bundle), "${nibName}.xib")
        documents[key] = parsed
        return parsed
    }

    // The file "<nibName>.xib" anywhere in the bundle; the shortest path wins, as Bundle's lookup.
    private fun read(nibName: String, bundle: Bundle): String {
        val fileName = "${nibName}.xib"
        val path = bundle.paths.filter { it == fileName || it.endsWith("/${fileName}") }.minByOrNull { it.length }
            ?: throw IllegalStateException("Could not load NIB in bundle with name '${nibName}'")
        val stream = bundle.open(path) ?: throw IllegalStateException("Could not open NIB '${path}'")
        return stream.use { String(it.readBytes(), Charsets.UTF_8) }
    }
}
