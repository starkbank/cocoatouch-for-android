package Foundation.android

import android.content.Context
import java.io.File
import java.io.InputStream


// Where Bundle reads its files from, with the relative path of each (the asset `Bundle.index`).
interface AssetSource {

    val paths: List<String>

    fun open(path: String): InputStream?
}


class AndroidAssetSource(val context: Context) : AssetSource {

    override val paths: List<String> by lazy {
        val stream = try {
            context.assets.open("Bundle.index")
        } catch (error: java.io.IOException) {
            null
        }
        stream?.bufferedReader()?.use { reader -> reader.readLines().map { it.trim() }.filter { it.isNotEmpty() } } ?: listOf()
    }

    override fun open(path: String): InputStream? {
        return try {
            context.assets.open(path)
        } catch (error: java.io.IOException) {
            null
        }
    }
}


// A folder as a bundle, for tests that load a xib or a catalog without a device.
class DirectoryAssetSource(private val root: File) : AssetSource {

    override val paths: List<String> by lazy {
        root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path.replace(File.separatorChar, '/') }.sorted().toList()
    }

    override fun open(path: String): InputStream? {
        val file = File(root, path)
        return if (file.isFile) file.inputStream() else null
    }
}
