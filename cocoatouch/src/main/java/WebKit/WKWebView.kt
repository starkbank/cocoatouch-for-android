package WebKit

import Foundation.*
import UIKit.UIApplication
import UIKit.UIResponder
import UIKit.UIScreen
import UIKit.UIScrollView
import UIKit.UIView
import android.annotation.SuppressLint
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlin.math.max
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener


// A web page inside the app: Android's WebView behind WKWebView's names.
//
// What the page says to the app goes through window.webkit.messageHandlers.<name>.postMessage, as
// on iOS: each handler of the configuration is a JavaScript interface of the WebView, and
// loadHTMLString writes the few lines that give it WebKit's shape at the top of the page.
//
// Android keeps cookies and web storage for the whole app, not for one web view. A web view whose
// data store is not persistent clears both when it is made and when it leaves the screen for good,
// so nothing of its pages stays on the phone.
//
// The keyboard: as WKWebView does, the page ends above it. The WebView is laid out short of the
// part of this view the keyboard covers.
open class WKWebView : UIView {

    val configuration: WKWebViewConfiguration
    val scrollView: UIScrollView
    open var navigationDelegate: WKNavigationDelegate? = null

    private val webView: WebView
    private val container: FrameLayout
    private var keyboardObservers: List<Any> = listOf()
    private var isReleased = false

    @SuppressLint("SetJavaScriptEnabled")
    constructor(frame: CGRect, configuration: WKWebViewConfiguration) : super(frame) {
        this.configuration = configuration
        val context = UIApplication.shared.context
        webView = WebView(context)
        container = FrameLayout(context)
        scrollView = WKScrollView(webView)
        if (!configuration.websiteDataStore.isPersistent) {
            clearWebsiteData()
        }
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webViewClient = NavigationClient()
        for (name in configuration.userContentController.handlerNames) {
            webView.addJavascriptInterface(MessageBridge(name), bridgeName(name))
        }
        container.addView(webView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        widget.installNativeView(container, isAccessible = true)
    }

    @Suppress("UNUSED_PARAMETER")
    open fun loadHTMLString(string: String, baseURL: URL?): WKNavigation? {
        if (isReleased) {
            return null
        }
        webView.loadDataWithBaseURL(baseURL?.absoluteString, withMessageHandlers(string), "text/html", "UTF-8", null)
        return WKNavigation()
    }

    open fun evaluateJavaScript(javaScriptString: String, completionHandler: ((Any?, Error?) -> Unit)? = null) {
        if (isReleased) {
            completionHandler?.invoke(null, NSError(domain = "WKErrorDomain", code = 3))
            return
        }
        webView.evaluateJavascript(javaScriptString) { answer ->
            completionHandler?.invoke(decoded(json = answer), null)
        }
    }

    //
    // The screen
    //
    override fun didMoveToWindow() {
        super.didMoveToWindow()
        if (window != null) {
            return followKeyboard()
        }
        stopFollowingKeyboard()
        DispatchQueue.main.async {
            if (this.window == null) {
                this.release()
            }
        }
    }

    // A web view that left the screen and was not put back by the end of that turn is over, as iOS
    // frees one nobody shows: Android only frees a WebView that is destroyed.
    private fun release() {
        if (isReleased) {
            return
        }
        isReleased = true
        webView.stopLoading()
        container.removeView(webView)
        webView.destroy()
        if (!configuration.websiteDataStore.isPersistent) {
            clearWebsiteData()
        }
    }

    private fun clearWebsiteData() {
        runCatching { CookieManager.getInstance().removeAllCookies(null) }
        runCatching { WebStorage.getInstance().deleteAllData() }
    }

    //
    // Keyboard
    //
    private fun followKeyboard() {
        if (!keyboardObservers.isEmpty()) {
            return
        }
        keyboardObservers = listOf(UIResponder.keyboardWillChangeFrameNotification, UIResponder.keyboardWillHideNotification).map { name ->
            NotificationCenter.default.addObserver(forName = name, `object` = null, queue = null) { notification ->
                val isHiding = notification.name == UIResponder.keyboardWillHideNotification
                this.endAbove(keyboard = if (isHiding) null else notification.userInfo?.get(UIResponder.keyboardFrameEndUserInfoKey) as? CGRect)
            }
        }
    }

    private fun stopFollowingKeyboard() {
        for (observer in keyboardObservers) {
            NotificationCenter.default.removeObserver(observer)
        }
        keyboardObservers = listOf()
        endAbove(keyboard = null)
    }

    private fun endAbove(keyboard: CGRect?) {
        val window = window
        val covered = if (keyboard == null || window == null) 0.0 else max(0.0, convert(bounds, to = window).maxY - keyboard.minY)
        val margin = (covered * UIScreen.main.scale).roundToInt()
        val params = webView.layoutParams as? FrameLayout.LayoutParams ?: return
        if (params.bottomMargin == margin) {
            return
        }
        params.bottomMargin = margin
        webView.layoutParams = params
    }

    //
    // Messages from the page
    //
    private fun bridgeName(name: String): String {
        return "cocoatouchMessageHandler_" + name
    }

    // The lines that make window.webkit.messageHandlers out of the JavaScript interfaces, placed
    // where they run before any script of the page.
    private fun withMessageHandlers(page: String): String {
        val names = configuration.userContentController.handlerNames
        if (names.isEmpty()) {
            return page
        }
        var script = "<script>window.webkit = window.webkit || {}; window.webkit.messageHandlers = window.webkit.messageHandlers || {};"
        for (name in names) {
            script += " window.webkit.messageHandlers[\"" + name + "\"] = { postMessage: function (body) { " +
                bridgeName(name) + ".postMessage(JSON.stringify(body === undefined ? null : body)) } };"
        }
        script += "</script>"
        val head = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(page)
        if (head != null) {
            return page.substring(0, head.range.last + 1) + script + page.substring(head.range.last + 1)
        }
        val doctype = Regex("^\\s*<!doctype[^>]*>", RegexOption.IGNORE_CASE).find(page)
        if (doctype != null) {
            return page.substring(0, doctype.range.last + 1) + script + page.substring(doctype.range.last + 1)
        }
        return script + page
    }

    private fun received(name: String, json: String) {
        val handler = configuration.userContentController.handler(name = name) ?: return
        val message = WKScriptMessage(name = name, body = decoded(json = json) ?: NSNull())
        handler.userContentController(configuration.userContentController, didReceive = message)
    }

    // What JavaScript hands over, as WebKit gives it: a text, a number, a boolean, a list, a
    // dictionary, or nil for null and undefined.
    private fun decoded(json: String?): Any? {
        if (json == null || json == "null" || json == "undefined") {
            return null
        }
        return runCatching { plain(JSONTokener(json).nextValue()) }.getOrNull()
    }

    private fun plain(value: Any?): Any? {
        if (value == null || value === JSONObject.NULL) {
            return null
        }
        if (value is JSONObject) {
            val map = mutableMapOf<String, Any?>()
            for (key in value.keys()) {
                map[key] = plain(value.opt(key))
            }
            return map
        }
        if (value is JSONArray) {
            return (0 until value.length()).map { plain(value.opt(it)) }
        }
        return value
    }

    // The WebView calls a JavaScript interface on a thread of its own.
    private inner class MessageBridge(private val name: String) {

        @JavascriptInterface
        fun postMessage(json: String) {
            DispatchQueue.main.async {
                this@WKWebView.received(name = name, json = json)
            }
        }
    }

    // Only the page itself failing to load is a navigation that failed; a script or an image of it
    // that fails is the page's to notice.
    private inner class NavigationClient : WebViewClient() {

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) {
                return
            }
            val failure = NSError(domain = "NSURLErrorDomain", code = error.errorCode, userInfo = mapOf("NSLocalizedDescription" to error.description.toString()))
            navigationDelegate?.webViewDidFailProvisionalNavigationWithError(this@WKWebView, didFailProvisionalNavigation = null, withError = failure)
        }
    }

    // bounces is the one thing the app asks of the page's scroll view: Android's glow and stretch at
    // the ends of the page.
    private class WKScrollView(private val webView: WebView) : UIScrollView(frame = CGRect(x = 0.0, y = 0.0, width = 0.0, height = 0.0)) {

        override var bounces: Boolean = true
            set(value) {
                field = value
                webView.overScrollMode = if (value) View.OVER_SCROLL_IF_CONTENT_SCROLLS else View.OVER_SCROLL_NEVER
            }
    }
}
