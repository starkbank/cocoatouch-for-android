package WebKit

import Foundation.*


open class WKWebViewConfiguration {

    open var websiteDataStore: WKWebsiteDataStore = WKWebsiteDataStore.default()
    open var userContentController: WKUserContentController = WKUserContentController()
}


// Where a web view's pages keep their cookies and storage: on the phone, or nowhere once the web
// view is gone.
open class WKWebsiteDataStore private constructor(val isPersistent: Boolean) {

    companion object {

        private val persistent = WKWebsiteDataStore(isPersistent = true)

        fun default(): WKWebsiteDataStore {
            return persistent
        }

        fun nonPersistent(): WKWebsiteDataStore {
            return WKWebsiteDataStore(isPersistent = false)
        }
    }
}


// The handlers a page reaches at window.webkit.messageHandlers.<name>. As WebKit does, it holds
// each handler strongly.
open class WKUserContentController {

    private val handlers: MutableMap<String, WKScriptMessageHandler> = mutableMapOf()

    internal val handlerNames: List<String>
        get() {
            return handlers.keys.toList()
        }

    open fun add(scriptMessageHandler: WKScriptMessageHandler, name: String) {
        handlers[name] = scriptMessageHandler
    }

    open fun removeScriptMessageHandler(forName: String) {
        handlers.remove(forName)
    }

    internal fun handler(name: String): WKScriptMessageHandler? {
        return handlers[name]
    }
}


interface WKScriptMessageHandler {

    fun userContentController(userContentController: WKUserContentController, didReceive: WKScriptMessage)
}


open class WKScriptMessage(val name: String, val body: Any)


open class WKNavigation


// WebKit's two failures share the name webView(_:...:withError:) and their parameter types, so each
// carries its labels in its name, as the table view's delegate methods do.
interface WKNavigationDelegate {

    fun webViewDidFailWithError(webView: WKWebView, didFail: WKNavigation?, withError: Error) {}

    fun webViewDidFailProvisionalNavigationWithError(webView: WKWebView, didFailProvisionalNavigation: WKNavigation?, withError: Error) {}
}
