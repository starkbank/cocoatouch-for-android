package UIKit

import Foundation.AndroidRuntime
import Foundation.Date
import UIKit.android.CocoaTouchInitializer
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit


// The card detail page's copy: sensitive, cleared at its deadline unless the app copied something
// else meanwhile, and cleared at the next process start when the process died before the deadline.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UIPasteboardTest {

    private lateinit var clipboard: ClipboardManager
    private lateinit var stored: SharedPreferences

    @Before
    fun setUp() {
        val application = RuntimeEnvironment.getApplication()
        AndroidRuntime.context = application
        clipboard = application.getSystemService(ClipboardManager::class.java)
        stored = application.getSharedPreferences(UIPasteboard.preferencesName, Context.MODE_PRIVATE)
        // The pasteboard outlives a test: drop what an earlier one left pending.
        UIPasteboard.general.string = null
    }

    @Test
    fun anExpiringCopyIsSensitiveAndLeavesAtItsDeadline() {
        copyExpiring("4111111111111111", seconds = 60.0)
        assertEquals("4111111111111111", clipText())
        assertTrue(clipboard.primaryClipDescription!!.extras!!.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
        ShadowLooper.idleMainLooper(59, TimeUnit.SECONDS)
        assertEquals("4111111111111111", clipText())
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertNull(clipText())
        assertNull("nothing left to enforce", stored.getString(UIPasteboard.tokenKey, null))
    }

    @Test
    fun aLaterCopyFromTheAppIsNotCleared() {
        copyExpiring("123", seconds = 60.0)
        UIPasteboard.general.string = "purchase-id"
        ShadowLooper.idleMainLooper(61, TimeUnit.SECONDS)
        assertEquals("purchase-id", clipText())
        assertNull(stored.getString(UIPasteboard.tokenKey, null))
    }

    @Test
    fun aReadableClipOfAnotherAppIsNotCleared() {
        copyExpiring("123", seconds = 60.0)
        clipboard.setPrimaryClip(ClipData.newPlainText("other", "from another app"))
        ShadowLooper.idleMainLooper(61, TimeUnit.SECONDS)
        assertEquals("from another app", clipText())
    }

    @Test
    fun aDeadlinePassedWhileTheProcessWasDeadIsClearedAtStart() {
        // What a process that died with an expiring copy on the clipboard left: the clip, its token
        // and its deadline, and no timer.
        clipboard.setPrimaryClip(ClipData.newPlainText("token-1", "123"))
        stored.edit().putString(UIPasteboard.tokenKey, "token-1").putLong(UIPasteboard.deadlineKey, System.currentTimeMillis() - 1000).commit()
        Robolectric.setupContentProvider(CocoaTouchInitializer::class.java)
        assertNull(clipText())
        assertNull(stored.getString(UIPasteboard.tokenKey, null))
    }

    @Test
    fun aDeadlineStillAheadAtStartIsTimedAgain() {
        clipboard.setPrimaryClip(ClipData.newPlainText("token-2", "123"))
        stored.edit().putString(UIPasteboard.tokenKey, "token-2").putLong(UIPasteboard.deadlineKey, System.currentTimeMillis() + 10_000).commit()
        Robolectric.setupContentProvider(CocoaTouchInitializer::class.java)
        assertEquals("123", clipText())
        ShadowLooper.idleMainLooper(11, TimeUnit.SECONDS)
        assertNull(clipText())
    }

    private fun copyExpiring(text: String, seconds: Double) {
        UIPasteboard.general.setItems(
            listOf(mapOf("public.utf8-plain-text" to text)),
            options = mapOf(UIPasteboard.OptionsKey.localOnly to true, UIPasteboard.OptionsKey.expirationDate to Date().addingTimeInterval(seconds))
        )
    }

    private fun clipText(): String? {
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount == 0) {
            return null
        }
        return clip.getItemAt(0).text?.toString()
    }
}
