package UIKit.android

import Foundation.AndroidRuntime
import UIKit.UIPasteboard
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri


// Runs before Application.onCreate (a provider of the library's manifest), so Foundation and
// UIKit have the application Context before any app code builds a view.
class CocoaTouchInitializer : ContentProvider() {

    override fun onCreate(): Boolean {
        val context = context ?: return false
        AndroidRuntime.context = context.applicationContext ?: context
        // What a dead process left behind: an expired copy on the clipboard, files it was sharing.
        UIPasteboard.general.clearIfExpired()
        ShareSheet.clearSharedFiles(AndroidRuntime.context)
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        return null
    }

    override fun getType(uri: Uri): String? {
        return null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        return null
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        return 0
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        return 0
    }
}
