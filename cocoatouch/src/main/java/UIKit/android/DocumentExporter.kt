package UIKit.android

import Foundation.*
import UIKit.UIApplication
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import java.util.UUID


// UIDocumentPickerViewController's export on Android's Storage Access Framework. One file is
// ACTION_CREATE_DOCUMENT with its name and type (the person may rename it and picks where); several
// are ACTION_OPEN_DOCUMENT_TREE (the person picks a folder) and each is created in it under its own
// name. The bytes are copied off the main thread; completion runs on the main queue with the
// documents written, or null when the person cancelled or nothing could be written.
internal object DocumentExporter {

    // Returns false when there is no Activity to show the picker from.
    fun export(urls: List<URL>, asCopy: Boolean, directoryURL: URL?, completion: (List<URL>?) -> Unit): Boolean {
        val activity = UIApplication.shared.activity ?: return false
        val files = urls.filter { it.isFileURL }.map { File(it.path) }.filter { it.isFile }
        if (files.isEmpty()) {
            DispatchQueue.main.async { completion(null) }
            return true
        }
        val intent = if (files.size == 1) createIntent(files[0]) else Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        val start = directoryURL?.let { Uri.parse(it.absoluteString) }
        if (start != null && start.scheme == "content") {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, start)
        }
        val key = "export-" + UUID.randomUUID().toString()
        var launcher: androidx.activity.result.ActivityResultLauncher<Intent>? = null
        launcher = activity.activityResultRegistry.register(key, ActivityResultContracts.StartActivityForResult()) { result ->
            launcher?.unregister()
            val picked = result.data?.data
            if (result.resultCode != Activity.RESULT_OK || picked == null) {
                completion(null)
                return@register
            }
            DispatchQueue.global().async {
                val written = write(files, picked, activity)
                if (written != null && !asCopy) {
                    files.forEach { it.delete() }
                }
                DispatchQueue.main.async { completion(written) }
            }
        }
        launcher.launch(intent)
        return true
    }

    private fun createIntent(file: File): Intent {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = mimeType(file)
        intent.putExtra(Intent.EXTRA_TITLE, file.name)
        return intent
    }

    // The documents written, or null when one could not be.
    private fun write(files: List<File>, picked: Uri, activity: Activity): List<URL>? {
        val resolver = activity.contentResolver
        return try {
            if (files.size == 1) {
                copy(files[0], picked, activity)
                return listOfNotNull(URL(string = picked.toString()))
            }
            val folder = DocumentsContract.buildDocumentUriUsingTree(picked, DocumentsContract.getTreeDocumentId(picked))
            files.map { file ->
                val document = DocumentsContract.createDocument(resolver, folder, mimeType(file), file.name) ?: return null
                copy(file, document, activity)
                URL(string = document.toString()) ?: return null
            }
        } catch (error: Exception) {
            null
        }
    }

    private fun copy(file: File, document: Uri, activity: Activity) {
        val output = activity.contentResolver.openOutputStream(document, "wt") ?: throw java.io.IOException("cannot write $document")
        output.use { stream -> file.inputStream().use { it.copyTo(stream) } }
    }

    private fun mimeType(file: File): String {
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
    }
}
