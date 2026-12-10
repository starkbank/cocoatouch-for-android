package UIKit.android

import Foundation.NSUserActivity
import Foundation.NSUserActivityTypeBrowsingWeb
import UIKit.UIApplicationDelegate
import UIKit.UIOpenURLContext
import UIKit.UIResponder
import UIKit.UIScene
import UIKit.UISceneSession
import UIKit.UIWindowSceneDelegate
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config


class UIActivityLinksDelegate : UIResponder(), UIApplicationDelegate, UIWindowSceneDelegate {

    companion object {

        var launchContexts: Set<UIOpenURLContext>? = null
        var launchActivities: Set<NSUserActivity>? = null
        val opened = mutableListOf<String>()
        val continued = mutableListOf<NSUserActivity>()
    }

    override fun scene(scene: UIScene, willConnectTo: UISceneSession, options: UIScene.ConnectionOptions) {
        launchContexts = options.urlContexts
        launchActivities = options.userActivities
    }

    override fun scene(scene: UIScene, openURLContexts: Set<UIOpenURLContext>) {
        opened += openURLContexts.map { it.url.absoluteString }
    }

    override fun scene(scene: UIScene, `continue`: NSUserActivity) {
        continued += `continue`
    }
}


@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UIActivityLinksTest {

    private fun view(address: String): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(address))
    }

    @Test
    fun aWebLinkIsAUserActivityAndAnyOtherLinkAnOpenUrlContext() {
        val application = RuntimeEnvironment.getApplication()
        val metaData = Bundle()
        metaData.putString("UIApplicationDelegate", UIActivityLinksDelegate::class.java.name)
        Shadows.shadowOf(application.packageManager).getInternalMutablePackageInfo(application.packageName).applicationInfo!!.metaData = metaData
        val link = "https://example.com/invite/5012345678901234#info=QUJD"

        val controller = Robolectric.buildActivity(UIActivity::class.java, view(link))
        controller.get().setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_NoActionBar)
        controller.create()

        assertEquals(setOf<UIOpenURLContext>(), UIActivityLinksDelegate.launchContexts)
        val launched = UIActivityLinksDelegate.launchActivities!!.single()
        assertEquals(NSUserActivityTypeBrowsingWeb, launched.activityType)
        assertEquals(link, launched.webpageURL?.absoluteString)
        assertTrue(UIActivityLinksDelegate.continued.isEmpty())

        controller.newIntent(view("http://example.com/invite/77"))
        controller.newIntent(view("example://challenge?id=1"))
        controller.newIntent(Intent(Intent.ACTION_MAIN))

        assertEquals(listOf("http://example.com/invite/77"), UIActivityLinksDelegate.continued.map { it.webpageURL?.absoluteString })
        assertEquals(listOf(NSUserActivityTypeBrowsingWeb), UIActivityLinksDelegate.continued.map { it.activityType })
        assertEquals(listOf("example://challenge?id=1"), UIActivityLinksDelegate.opened)
    }
}
