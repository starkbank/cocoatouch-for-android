package WebKit

import Foundation.AndroidRuntime
import Foundation.CGRect
import Foundation.URL
import UIKit.UIViewController
import UIKit.UIWindow
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper


// WKWebView over Android's WebView: what the app's help chat relies on. The page reaches the app
// through window.webkit.messageHandlers, a web view that keeps nothing clears what Android keeps
// for the whole app, and one that left the screen is destroyed.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WKWebViewTest {

    private class Handler : WKScriptMessageHandler {

        val messages = ArrayList<WKScriptMessage>()

        override fun userContentController(userContentController: WKUserContentController, didReceive: WKScriptMessage) {
            messages.add(didReceive)
        }
    }

    private val blank = CGRect(x = 0.0, y = 0.0, width = 0.0, height = 0.0)
    private val page = "<!doctype html>\n<html>\n<head>\n<title>x</title>\n</head>\n<body><script>tell()</script></body>\n</html>"

    @Before
    fun setUp() {
        AndroidRuntime.context = RuntimeEnvironment.getApplication()
    }

    @Test
    fun thePageIsLoadedAtItsAddressWithTheHandlersBeforeItsScripts() {
        val (web, _) = webView(handlerName = "helpChat")
        web.loadHTMLString(page, baseURL = URL(string = "https://web.example.com"))
        val loaded = shadowOf(native(web)).lastLoadDataWithBaseURL
        assertEquals("https://web.example.com", loaded.baseUrl)
        assertEquals("text/html", loaded.mimeType)
        val handlers = loaded.data.indexOf("window.webkit.messageHandlers[\"helpChat\"]")
        assertTrue(handlers > loaded.data.indexOf("<head>"))
        assertTrue(handlers < loaded.data.indexOf("<title>"))
        assertTrue(loaded.data.endsWith("<body><script>tell()</script></body>\n</html>"))
    }

    @Test
    fun aPageWithNoHandlerIsLoadedAsItIs() {
        val web = WKWebView(frame = blank, configuration = WKWebViewConfiguration())
        web.loadHTMLString(page, baseURL = null)
        assertEquals(page, shadowOf(native(web)).lastLoadDataWithBaseURL.data)
    }

    @Test
    fun whatThePagePostsReachesItsHandlerOnTheMainQueue() {
        val (web, handler) = webView(handlerName = "helpChat")
        post(web, name = "helpChat", json = "\"opened\"")
        assertEquals(0, handler.messages.size)
        ShadowLooper.idleMainLooper()
        assertEquals(1, handler.messages.size)
        assertEquals("helpChat", handler.messages[0].name)
        assertEquals("opened", handler.messages[0].body)
    }

    @Test
    fun aMessageCarriesListsAndDictionaries() {
        val (web, handler) = webView(handlerName = "events")
        post(web, name = "events", json = "{\"kind\":\"closed\",\"marks\":[1,true,null]}")
        ShadowLooper.idleMainLooper()
        val body = handler.messages[0].body as Map<*, *>
        assertEquals("closed", body["kind"])
        assertEquals(listOf(1, true, null), body["marks"])
    }

    @Test
    fun aWebViewThatKeepsNothingClearsTheCookiesOfTheApp() {
        CookieManager.getInstance().setCookie("https://web.example.com", "chat=1")
        val configuration = WKWebViewConfiguration()
        WKWebView(frame = blank, configuration = configuration)
        assertEquals("chat=1", CookieManager.getInstance().getCookie("https://web.example.com"))
        configuration.websiteDataStore = WKWebsiteDataStore.nonPersistent()
        WKWebView(frame = blank, configuration = configuration)
        assertNull(CookieManager.getInstance().getCookie("https://web.example.com"))
    }

    @Test
    fun aWebViewThatLeftTheScreenIsDestroyedAndOneOnlyMovedIsNot() {
        val window = UIWindow(frame = CGRect(x = 0.0, y = 0.0, width = 393.0, height = 852.0))
        val root = UIViewController()
        window.rootViewController = root
        window.makeKeyAndVisible()
        val (web, _) = webView(handlerName = "helpChat")
        val android = native(web)
        root.view.addSubview(web)
        ShadowLooper.idleMainLooper()
        web.removeFromSuperview()
        root.view.addSubview(web)
        ShadowLooper.idleMainLooper()
        assertFalse(shadowOf(android).wasDestroyCalled())
        web.removeFromSuperview()
        ShadowLooper.idleMainLooper()
        assertTrue(shadowOf(android).wasDestroyCalled())
        assertNull(web.loadHTMLString(page, baseURL = null))
        window.rootViewController = null
    }

    @Test
    fun bouncesOffTakesAndroidsOverscrollAway() {
        val (web, _) = webView(handlerName = "helpChat")
        web.scrollView.bounces = false
        assertEquals(View.OVER_SCROLL_NEVER, native(web).overScrollMode)
    }

    private fun webView(handlerName: String): Pair<WKWebView, Handler> {
        val handler = Handler()
        val configuration = WKWebViewConfiguration()
        configuration.userContentController.add(handler, name = handlerName)
        return Pair(WKWebView(frame = blank, configuration = configuration), handler)
    }

    private fun native(web: WKWebView): WebView {
        val container = web.widget.nativeView as ViewGroup
        return container.getChildAt(0) as WebView
    }

    // What window.webkit.messageHandlers.<name>.postMessage ends up calling.
    private fun post(web: WKWebView, name: String, json: String) {
        val bridge = shadowOf(native(web)).getJavascriptInterface("cocoatouchMessageHandler_" + name)
        val method = bridge.javaClass.getDeclaredMethod("postMessage", String::class.java)
        method.isAccessible = true
        method.invoke(bridge, json)
    }
}
