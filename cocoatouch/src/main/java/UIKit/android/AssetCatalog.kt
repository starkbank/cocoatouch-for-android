package UIKit.android

import Foundation.*
import org.json.JSONObject


// The app's Assets.xcassets as the main bundle holds it: every "<name>.imageset",
// "<name>.colorset" and "<name>.appiconset" folder, found by name wherever it sits in the
// catalog's groups.
internal object AssetCatalog {

    private var index: Map<String, String>? = null

    // The folder of the set, like "Assets.xcassets/Home/homeHelp.imageset", or null.
    fun folder(name: String, kind: String): String? {
        return catalogIndex()["${name}.${kind}"]
    }

    fun contents(folder: String): JSONObject? {
        val text = read("${folder}/Contents.json")?.toString(Charsets.UTF_8) ?: return null
        return runCatching { JSONObject(text) }.getOrNull()
    }

    fun read(path: String): ByteArray? {
        val stream = runCatching { Bundle.main.open(path) }.getOrNull() ?: return null
        return stream.use { it.readBytes() }
    }

    @Synchronized
    private fun catalogIndex(): Map<String, String> {
        val existing = index
        if (existing != null) {
            return existing
        }
        val found = HashMap<String, String>()
        for (path in Bundle.main.paths) {
            if (!path.contains(".xcassets/")) {
                continue
            }
            val parts = path.split('/')
            for (count in parts.indices) {
                val part = parts[count]
                if (part.endsWith(".imageset") || part.endsWith(".colorset") || part.endsWith(".appiconset")) {
                    found.putIfAbsent(part, parts.subList(0, count + 1).joinToString("/"))
                    break
                }
            }
        }
        index = found
        return found
    }
}
