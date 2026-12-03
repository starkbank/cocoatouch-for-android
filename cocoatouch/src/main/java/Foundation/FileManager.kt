package Foundation

import java.io.File
import java.io.IOException


class FileManager private constructor() {

    companion object {
        val default = FileManager()
    }

    enum class SearchPathDirectory {
        documentDirectory
    }

    class SearchPathDomainMask private constructor(rawValue: Int) : OptionSet<SearchPathDomainMask>(rawValue) {

        constructor(vararg members: SearchPathDomainMask) : this(members.fold(0) { bits, member -> bits or member.rawValue })

        override fun make(rawValue: Int): SearchPathDomainMask {
            return SearchPathDomainMask(rawValue)
        }

        companion object {
            val userDomainMask: SearchPathDomainMask
                get() = SearchPathDomainMask(1)
        }
    }

    // The app's own folders, as iOS's sandbox: Documents is the app's files folder on Android (the
    // system temporary folder's Documents under a JVM test). Only the user domain has one.
    fun urls(`for`: SearchPathDirectory, `in`: SearchPathDomainMask): List<URL> {
        if (!`in`.contains(SearchPathDomainMask.userDomainMask)) {
            return listOf()
        }
        val folder = if (AndroidRuntime.isConfigured) AndroidRuntime.context.filesDir.path else File(System.getProperty("java.io.tmpdir"), "Documents").path
        return listOf(URL(fileURLWithPath = folder, isDirectory = true))
    }

    // The application's cache folder on Android, the system temporary folder under a JVM test.
    val temporaryDirectory: URL
        get() {
            val folder = if (AndroidRuntime.isConfigured) AndroidRuntime.context.cacheDir.path else System.getProperty("java.io.tmpdir")
            return URL(fileURLWithPath = folder, isDirectory = true)
        }

    fun fileExists(atPath: String): Boolean {
        return File(atPath).exists()
    }

    // Throws when there is nothing to remove, as Swift.
    fun removeItem(at: URL) {
        val file = File(at.path)
        if (!file.exists()) {
            throw IOException("no such file: ${file.path}")
        }
        if (!file.deleteRecursively()) {
            throw IOException("cannot remove: ${file.path}")
        }
    }

    fun createDirectory(at: URL, withIntermediateDirectories: Boolean) {
        val folder = File(at.path)
        val isCreated = if (withIntermediateDirectories) folder.mkdirs() || folder.isDirectory else folder.mkdir()
        if (!isCreated) {
            throw IOException("cannot create: ${folder.path}")
        }
    }
}
