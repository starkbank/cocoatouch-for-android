package UIKit

import Foundation.*
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle


// The system clipboard. changeCount counts the changes this app sees (its own writes and the
// system's clip changes while it runs).
class UIPasteboard private constructor() {

    private var memory: String? = null
    private var expiry: Runnable? = null
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var isListening = false

    var changeCount: Int = 0
        private set

    var string: String?
        get() {
            val manager = manager() ?: return memory
            val clip = manager.primaryClip ?: return null
            if (clip.itemCount == 0) {
                return null
            }
            return clip.getItemAt(0).text?.toString()
        }
        set(value) {
            write(value, isSensitive = false, expiration = null)
        }

    val hasStrings: Boolean
        get() {
            return string != null
        }

    // Only plain text items are kept (the first one); .localOnly and .expirationDate mark the clip
    // sensitive (it is not shown in the keyboard's suggestions nor in the system's copy preview),
    // .expirationDate clears it then unless the app copied something else meanwhile.
    fun setItems(items: List<Map<String, Any>>, options: Map<OptionsKey, Any> = mapOf()) {
        val text = items.firstOrNull()?.values?.firstOrNull { it is String } as? String
        val expiration = options[OptionsKey.expirationDate] as? Date
        write(text, isSensitive = options[OptionsKey.localOnly] == true || expiration != null, expiration = expiration)
    }

    // An expiry whose deadline passed while the app was away or its process dead clears the clip now
    // (CocoaTouchInitializer at process start, UIActivity on return to the foreground); one still
    // ahead is timed again, since the timer dies with the process.
    internal fun clearIfExpired() {
        val manager = manager() ?: return
        val stored = storedExpiry() ?: return
        val remaining = stored.deadline - System.currentTimeMillis()
        if (remaining > 0) {
            schedule(stored, delay = remaining)
            return
        }
        expire(manager, stored)
    }

    private fun write(text: String?, isSensitive: Boolean, expiration: Date?) {
        listen()
        changeCount += 1
        val manager = manager()
        if (manager == null) {
            memory = text
            return
        }
        // Any later write of the app replaces the clip a pending expiry was for.
        cancelExpiry()
        if (text == null) {
            clear(manager)
            return
        }
        // The clip's label is the expiry's token: the app knows the clip it wrote without reading it.
        val token = if (expiration != null) java.util.UUID.randomUUID().toString() else ""
        val clip = ClipData.newPlainText(token, text)
        if (isSensitive) {
            val extras = PersistableBundle()
            extras.putBoolean(if (Build.VERSION.SDK_INT >= 33) android.content.ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
            clip.description.extras = extras
        }
        val date = expiration
        if (date != null) {
            val delay = ((date.timeIntervalSinceNow) * 1000).toLong().coerceAtLeast(0)
            val pending = Expiry(token = token, deadline = System.currentTimeMillis() + delay)
            // Kept before the clip is written: a process that dies in between still clears it.
            store(pending)
            schedule(pending, delay = delay)
        }
        ignoreNextChange = true
        manager.setPrimaryClip(clip)
    }

    //
    // Expiry: the token and the deadline of the last expiring copy, kept across processes (never the text)
    //
    private class Expiry(
        val token: String,
        val deadline: Long
    )

    private fun schedule(pending: Expiry, delay: Long) {
        expiry?.let { handler.removeCallbacks(it) }
        val task = Runnable {
            val stored = storedExpiry()
            val manager = manager()
            if (stored == null || stored.token != pending.token || manager == null) {
                return@Runnable
            }
            expire(manager, stored)
        }
        expiry = task
        handler.postDelayed(task, delay)
    }

    // Android 10+ lets only the focused app read the clipboard. Readable, the clip is cleared only if
    // it is still the one with the token; unreadable (the app is in the background), it is cleared
    // without looking.
    private fun expire(manager: ClipboardManager, pending: Expiry) {
        cancelExpiry()
        val description = manager.primaryClipDescription
        if (description != null && description.label?.toString() != pending.token) {
            return
        }
        clear(manager)
        changeCount += 1
    }

    private fun cancelExpiry() {
        expiry?.let { handler.removeCallbacks(it) }
        expiry = null
        preferences()?.edit()?.remove(tokenKey)?.remove(deadlineKey)?.commit()
    }

    private fun store(pending: Expiry) {
        preferences()?.edit()?.putString(tokenKey, pending.token)?.putLong(deadlineKey, pending.deadline)?.commit()
    }

    private fun storedExpiry(): Expiry? {
        val stored = preferences() ?: return null
        val token = stored.getString(tokenKey, null) ?: return null
        return Expiry(token = token, deadline = stored.getLong(deadlineKey, 0))
    }

    private fun preferences(): SharedPreferences? {
        if (!AndroidRuntime.isConfigured) {
            return null
        }
        return AndroidRuntime.context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    private fun clear(manager: ClipboardManager) {
        ignoreNextChange = true
        if (Build.VERSION.SDK_INT >= 28) {
            manager.clearPrimaryClip()
            return
        }
        manager.setPrimaryClip(ClipData.newPlainText("", ""))
    }

    private var ignoreNextChange = false

    private fun listen() {
        if (isListening) {
            return
        }
        val manager = manager() ?: return
        isListening = true
        manager.addPrimaryClipChangedListener {
            if (ignoreNextChange) {
                ignoreNextChange = false
                return@addPrimaryClipChangedListener
            }
            changeCount += 1
        }
    }

    private fun manager(): ClipboardManager? {
        if (!AndroidRuntime.isConfigured) {
            return null
        }
        return AndroidRuntime.context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }

    class OptionsKey(val rawValue: String) {

        override fun equals(other: Any?): Boolean {
            return other is OptionsKey && other.rawValue == rawValue
        }

        override fun hashCode(): Int {
            return rawValue.hashCode()
        }

        companion object {
            val localOnly = OptionsKey("com.apple.UIKit.pboard.localOnly")
            val expirationDate = OptionsKey("com.apple.UIKit.pboard.expirationDate")
        }
    }

    companion object {
        val general = UIPasteboard()

        internal const val preferencesName = "UIKit.UIPasteboard"
        internal const val tokenKey = "expiryToken"
        internal const val deadlineKey = "expiryDeadline"
    }
}
