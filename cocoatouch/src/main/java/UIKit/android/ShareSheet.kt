package UIKit.android

import Foundation.*
import UIKit.UIApplication
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID


// UIActivityViewController's Android side: one ACTION_SEND (or SEND_MULTIPLE) chooser with the
// items, files through this library's FileProvider. The provider serves only the share folder: each
// file shared is copied into a folder of its own share there, deleted when the sheet closes (and the
// whole share folder when the process starts again).
internal object ShareSheet {

    private const val chosenAction = "com.starkbank.cocoatouch.SHARE_CHOSEN"
    // The one folder cocoatouch_share_paths.xml exposes.
    private const val folderName = "cocoatouch-share"

    // Returns false when there is no Activity to show it from. completion gets the package of the
    // app chosen, when Android says, once the person is back.
    fun share(items: List<Any>, completion: (String?) -> Unit): Boolean {
        val activity = UIApplication.shared.activity ?: return false
        val texts = ArrayList<String>()
        val shareFolder = File(File(activity.cacheDir, folderName), UUID.randomUUID().toString())
        shareFolder.mkdirs()
        val uris = ArrayList<Uri>()
        val types = ArrayList<String>()
        for (item in items) {
            when (item) {
                is String -> texts.add(item)
                is URL -> {
                    if (!item.isFileURL) {
                        texts.add(item.absoluteString)
                        continue
                    }
                    val file = copy(File(item.path), into = shareFolder) ?: continue
                    uris.add(uriFor(file, activity))
                    types.add(mimeType(file))
                }
                is Data -> {
                    val file = File(shareFolder, UUID.randomUUID().toString())
                    file.writeBytes(dataBytes(item))
                    uris.add(uriFor(file, activity))
                    types.add("application/octet-stream")
                }
                else -> texts.add(item.toString())
            }
        }
        val intent = if (uris.size > 1) Intent(Intent.ACTION_SEND_MULTIPLE) else Intent(Intent.ACTION_SEND)
        intent.type = commonType(types, hasText = texts.isNotEmpty())
        if (texts.isNotEmpty()) {
            intent.putExtra(Intent.EXTRA_TEXT, texts.joinToString("\n"))
        }
        if (uris.size == 1) {
            intent.putExtra(Intent.EXTRA_STREAM, uris[0])
        }
        if (uris.size > 1) {
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        if (uris.isNotEmpty()) {
            val clip = ClipData.newRawUri(null, uris[0])
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            intent.clipData = clip
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        var chosen: String? = null
        val key = "share-" + UUID.randomUUID().toString()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, received: Intent) {
                @Suppress("DEPRECATION")
                val component = received.getParcelableExtra<ComponentName>(Intent.EXTRA_CHOSEN_COMPONENT)
                chosen = component?.packageName
            }
        }
        val action = "$chosenAction.$key"
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val callback = PendingIntent.getBroadcast(activity, key.hashCode(), Intent(action).setPackage(activity.packageName), flags)
        val chooser = Intent.createChooser(intent, null, callback.intentSender)
        var launcher: androidx.activity.result.ActivityResultLauncher<Intent>? = null
        launcher = activity.activityResultRegistry.register(key, ActivityResultContracts.StartActivityForResult()) {
            launcher?.unregister()
            try {
                activity.unregisterReceiver(receiver)
            } catch (error: IllegalArgumentException) {
                // Already gone with the Activity.
            }
            shareFolder.deleteRecursively()
            completion(chosen)
        }
        launcher.launch(chooser)
        return true
    }

    // Everything a share left behind, at process start: the sheet's own cleanup dies with the process.
    fun clearSharedFiles(context: Context) {
        File(context.cacheDir, folderName).deleteRecursively()
    }

    // The file, copied under its own name into the share's folder: the provider serves nothing else.
    private fun copy(file: File, into: File): File? {
        if (!file.isFile) {
            return null
        }
        val copy = File(into, file.name)
        file.copyTo(copy, overwrite = true)
        return copy
    }

    private fun uriFor(file: File, context: Context): Uri {
        return FileProvider.getUriForFile(context, context.packageName + ".cocoatouch.share", file)
    }

    private fun mimeType(file: File): String {
        val extension = file.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
    }

    private fun commonType(types: List<String>, hasText: Boolean): String {
        if (types.isEmpty()) {
            return "text/plain"
        }
        val distinct = types.toSet()
        if (distinct.size == 1 && !hasText) {
            return distinct.first()
        }
        val families = distinct.map { it.substringBefore('/') }.toSet()
        if (families.size == 1 && !hasText) {
            return families.first() + "/*"
        }
        return "*/*"
    }
}
