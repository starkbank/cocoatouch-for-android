package Foundation

import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.Executors
import javax.net.ssl.SSLException


// Calls on HttpURLConnection, on background threads, with no cache: every call goes to the
// network (or to a URLProtocol that stands in for it). Completion handlers run on a background thread.
class URLSession(private val configuration: URLSessionConfiguration = URLSessionConfiguration.default) {

    companion object {

        val shared = URLSession(URLSessionConfiguration.default).also { it.isShared = true }

        private val pool = Executors.newCachedThreadPool { runnable ->
            java.lang.Thread(runnable, "URLSession").also { it.isDaemon = true }
        }
    }

    private var isShared = false

    fun dataTask(with: URLRequest, completionHandler: (Data?, URLResponse?, Error?) -> Unit): URLSessionDataTask {
        return URLSessionDataTask(this, with, completionHandler)
    }

    fun dataTask(with: URL, completionHandler: (Data?, URLResponse?, Error?) -> Unit): URLSessionDataTask {
        return URLSessionDataTask(this, URLRequest(url = with), completionHandler)
    }

    internal fun start(task: URLSessionDataTask) {
        pool.execute { run(task) }
    }

    private fun run(task: URLSessionDataTask) {
        val request = task.request.copy()
        configuration.httpAdditionalHeaders?.forEach { (name, value) ->
            if (request.value(forHTTPHeaderField = name) == null) {
                request.setValue(value, forHTTPHeaderField = name)
            }
        }
        val classes = if (isShared) URLProtocol.registeredClasses() else configuration.protocolClasses ?: listOf()
        val client = TaskClient(task)
        val handler = URLProtocol.handler(classes, request, client)
        if (handler == null) {
            transport(task, request)
            return
        }
        task.handler = handler
        handler.startLoading()
    }

    private fun transport(task: URLSessionDataTask, request: URLRequest) {
        val url = request.url
        if (url == null || url.scheme?.lowercase() !in listOf("http", "https")) {
            task.finish(null, null, URLError(URLError.Code.unsupportedURL))
            return
        }
        var opened: HttpURLConnection? = null
        try {
            val connection = java.net.URL(url.absoluteString).openConnection() as HttpURLConnection
            opened = connection
            task.connection = connection
            connection.requestMethod = request.httpMethod ?: "GET"
            connection.useCaches = false
            connection.instanceFollowRedirects = true
            val timeout = (request.timeoutInterval * 1000).toInt()
            connection.connectTimeout = timeout
            connection.readTimeout = timeout
            request.allHTTPHeaderFields?.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            val body = request.httpBody
            if (body != null && !body.isEmpty) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            val headers = LinkedHashMap<String, String>()
            for ((name, values) in connection.headerFields) {
                if (name != null && values.isNotEmpty()) {
                    headers[name] = values.joinToString(", ")
                }
            }
            task.finish(Data(bytes), HTTPURLResponse(url, status, headers), null)
        } catch (error: IOException) {
            task.finish(null, null, URLError(codeOf(error, task)))
        } finally {
            opened?.disconnect()
        }
    }

    private fun codeOf(error: IOException, task: URLSessionDataTask): URLError.Code {
        return when {
            task.isCancelled -> URLError.Code.cancelled
            error is UnknownHostException || error is ConnectException || error is NoRouteToHostException -> URLError.Code.notConnectedToInternet
            error is SocketTimeoutException -> URLError.Code.timedOut
            error is SSLException -> URLError.Code.secureConnectionFailed
            error is SocketException -> URLError.Code.networkConnectionLost
            else -> URLError.Code.unknown
        }
    }

    // What a URLProtocol says back, folded into the task's one completion.
    private class TaskClient(private val task: URLSessionDataTask) : URLProtocolClient {

        private var response: URLResponse? = null
        private val received = Data()

        override fun urlProtocol(`protocol`: URLProtocol, didFailWithError: Error) {
            task.finish(null, null, didFailWithError)
        }

        override fun urlProtocol(`protocol`: URLProtocol, didReceive: URLResponse) {
            response = didReceive
        }

        override fun urlProtocol(`protocol`: URLProtocol, didLoad: Data) {
            received.append(didLoad)
        }

        override fun urlProtocolDidFinishLoading(`protocol`: URLProtocol) {
            task.finish(received, response, null)
        }
    }
}


class URLSessionDataTask internal constructor(
    private val session: URLSession,
    internal val request: URLRequest,
    private val completionHandler: (Data?, URLResponse?, Error?) -> Unit
) {

    @Volatile
    internal var isCancelled = false

    @Volatile
    internal var connection: HttpURLConnection? = null

    @Volatile
    internal var handler: URLProtocol? = null

    private var isFinished = false

    fun resume() {
        session.start(this)
    }

    fun cancel() {
        isCancelled = true
        handler?.stopLoading()
        connection?.disconnect()
        finish(null, null, URLError(URLError.Code.cancelled))
    }

    // The completion runs once, whichever of the answer and a cancel comes first.
    internal fun finish(data: Data?, response: URLResponse?, error: Error?) {
        synchronized(this) {
            if (isFinished) {
                return
            }
            isFinished = true
        }
        completionHandler(data, response, error)
    }
}
