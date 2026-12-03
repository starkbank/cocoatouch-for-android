package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit


class FailingUrlProtocol : URLProtocol() {

    companion object {
        var code = URLError.Code.notConnectedToInternet
    }

    override fun canInit(with: URLRequest): Boolean {
        return true
    }

    override fun startLoading() {
        client?.urlProtocol(this, didFailWithError = URLError(code))
    }
}

class AnsweringUrlProtocol : URLProtocol() {

    companion object {
        var seen: URLRequest? = null
    }

    override fun canInit(with: URLRequest): Boolean {
        return with.url?.host == "fake.test"
    }

    override fun startLoading() {
        seen = request
        val url = request.url!!
        client?.urlProtocol(this, didReceive = HTTPURLResponse(url, 201, null, mapOf("Content-Type" to "application/json; charset=utf-8", "X-Id" to "7")))
        client?.urlProtocol(this, didLoad = Data("{\"ok\"".utf8))
        client?.urlProtocol(this, didLoad = Data(":true}".utf8))
        client?.urlProtocolDidFinishLoading(this)
    }
}

class PolicyAnsweringUrlProtocol : URLProtocol() {

    override fun canInit(with: URLRequest): Boolean {
        return true
    }

    override fun startLoading() {
        val response = HTTPURLResponse(url = request.url!!, statusCode = 400, httpVersion = "HTTP/1.1", headerFields = null)
        client?.urlProtocol(this, didReceive = response, cacheStoragePolicy = URLCache.StoragePolicy.notAllowed)
        client?.urlProtocol(this, didLoad = Data("{}".utf8))
        client?.urlProtocolDidFinishLoading(this)
    }
}

class Observed : NSObject() {

    var offset: CGPoint = CGPoint.zero
        set(value) {
            willChangeValue(forKey = "offset")
            field = value
            didChangeValue(forKey = "offset")
        }

    private val secret = "hidden"
    private var list = listOf(1, 2)
}

class Listener {

    val received = ArrayList<String>()

    private fun heard(notification: Notification) {
        received.add("heard " + notification.name.rawValue)
    }

    private fun bare() {
        received.add("bare")
    }
}


class RuntimeTest {

    private fun session(vararg classes: kotlin.reflect.KClass<out URLProtocol>): URLSession {
        val configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = classes.toList()
        return URLSession(configuration = configuration)
    }

    private fun run(session: URLSession, request: URLRequest): Triple<Data?, URLResponse?, Error?> {
        val latch = CountDownLatch(1)
        var result: Triple<Data?, URLResponse?, Error?> = Triple(null, null, null)
        session.dataTask(with = request) { data, response, error ->
            result = Triple(data, response, error)
            latch.countDown()
        }.resume()
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        return result
    }

    @Test
    fun aProtocolCanFailEveryRequestLikeAnOfflinePhone() {
        FailingUrlProtocol.code = URLError.Code.timedOut
        val (data, response, error) = run(session(FailingUrlProtocol::class), URLRequest(url = URL(string = "https://api.starkbank.com/v2/x")))
        assertNull(data)
        assertNull(response)
        assertEquals(URLError.Code.timedOut, (error as? URLError)?.code)
    }

    @Test
    fun aProtocolAnswersWithItsCachePolicyAsFoundationWritesIt() {
        val (data, response, error) = run(session(PolicyAnsweringUrlProtocol::class), URLRequest(url = URL(string = "https://fake.test/v2/x")))
        assertNull(error)
        assertEquals(400, (response as? HTTPURLResponse)?.statusCode)
        assertEquals("{}", String(decoding = data!!, `as` = UTF8::class))
    }

    @Test
    fun aProtocolCanAnswerWithAResponseAndBody() {
        val request = URLRequest(url = URL(string = "https://fake.test/v2/x?a=1"))
        request.httpMethod = "POST"
        request.httpBody = Data("body".utf8)
        request.setValue("application/json", forHTTPHeaderField = "Content-Type")
        val (data, response, error) = run(session(AnsweringUrlProtocol::class), request)
        assertNull(error)
        val http = response as HTTPURLResponse
        assertEquals(201, http.statusCode)
        assertEquals("7", http.value(forHTTPHeaderField = "x-id"))
        assertEquals("application/json", http.mimeType)
        assertEquals("{\"ok\":true}", String(decoding = data!!, `as` = UTF8::class))
        assertEquals("POST", AnsweringUrlProtocol.seen?.httpMethod)
        assertEquals(Data("body".utf8), AnsweringUrlProtocol.seen?.httpBody)
        assertEquals("application/json", AnsweringUrlProtocol.seen?.value(forHTTPHeaderField = "content-type"))
    }

    @Test
    fun theSharedSessionUsesTheRegisteredClassesOnly() {
        URLProtocol.registerClass(FailingUrlProtocol::class)
        try {
            FailingUrlProtocol.code = URLError.Code.cancelled
            val (_, _, error) = run(URLSession.shared, URLRequest(url = URL(string = "https://api.starkbank.com/v2/x")))
            assertEquals(URLError.Code.cancelled, (error as? URLError)?.code)
        } finally {
            URLProtocol.unregisterClass(FailingUrlProtocol::class)
        }
    }

    @Test
    fun aNonHttpAddressIsUnsupportedAndTheCacheStoresNothing() {
        val (_, _, error) = run(session(), URLRequest(url = URL(string = "ftp://x.com/a")))
        assertEquals(URLError.Code.unsupportedURL, (error as? URLError)?.code)
        URLCache.shared = URLCache(memoryCapacity = 0, diskCapacity = 0)
        assertEquals(0, URLCache.shared.memoryCapacity)
    }

    @Test
    fun requestHeadersAreCaseInsensitiveAndRemovable() {
        val request = URLRequest(url = URL(string = "https://x.com"), timeoutInterval = 5.0)
        assertEquals("GET", request.httpMethod)
        assertEquals(5.0, request.timeoutInterval, 0.0)
        request.setValue("a", forHTTPHeaderField = "Access-Id")
        request.setValue("b", forHTTPHeaderField = "access-id")
        assertEquals(mapOf("access-id" to "b"), request.allHTTPHeaderFields)
        request.setValue(null, forHTTPHeaderField = "ACCESS-ID")
        assertNull(request.allHTTPHeaderFields)
    }

    @Test
    fun theMainQueueRunsOffTheCallingThread() {
        val latch = CountDownLatch(1)
        var onMain = false
        DispatchQueue.main.async {
            onMain = Thread.isMainThread
            latch.countDown()
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        assertTrue(onMain)
        assertFalse(Thread.isMainThread)
        assertEquals(7, DispatchQueue.main.sync { 7 })
    }

    @Test
    fun asyncAfterWaitsAndSerialQueuesKeepOrder() {
        val order = java.util.Collections.synchronizedList(ArrayList<Int>())
        val latch = CountDownLatch(3)
        val queue = DispatchQueue(label = "test.serial", qos = DispatchQoS.userInitiated)
        queue.async {
            order.add(1)
            latch.countDown()
        }
        queue.asyncAfter(deadline = DispatchTime.now() + 0.05) {
            order.add(3)
            latch.countDown()
        }
        queue.async {
            order.add(2)
            latch.countDown()
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        assertEquals(listOf(1, 2, 3), order.toList())
        val started = System.nanoTime()
        val done = CountDownLatch(1)
        DispatchQueue.global(qos = DispatchQoS.QoSClass.userInitiated).asyncAfter(deadline = DispatchTime.now() + 0.1) { done.countDown() }
        assertTrue(done.await(5, TimeUnit.SECONDS))
        assertTrue(System.nanoTime() - started >= 90_000_000L)
    }

    @Test
    fun timersFireInvalidateAndRepeat() {
        var count = 0
        val latch = CountDownLatch(3)
        val repeating = Timer.scheduledTimer(withTimeInterval = 0.01, repeats = true) {
            count += 1
            latch.countDown()
            if (count == 3) {
                it.invalidate()
            }
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        RunLoop.current.run(until = Date().addingTimeInterval(0.1))
        assertEquals(3, count)
        assertFalse(repeating.isValid)
        var fired = false
        val once = Timer.scheduledTimer(withTimeInterval = 60.0, repeats = false) { fired = true }
        once.fire()
        assertTrue(fired)
        assertFalse(once.isValid)
        val cancelled = Timer.scheduledTimer(withTimeInterval = 0.01, repeats = false) { throw IllegalStateException() }
        cancelled.invalidate()
        RunLoop.current.run(until = Date().addingTimeInterval(0.1))
    }

    @Test
    fun notificationsReachSelectorsAndBlocksAndStopWhenRemoved() {
        val center = NotificationCenter()
        val name = Notification.Name("test.event")
        val listener = Listener()
        center.addObserver(listener, selector = Selector("heard"), name = name, `object` = null)
        center.addObserver(listener, selector = Selector("bare"), name = name, `object` = null)
        val blocks = ArrayList<Any?>()
        val token = center.addObserver(forName = name, `object` = null, queue = null) { blocks.add(it.userInfo?.get("k")) }
        center.post(name = name, `object` = null, userInfo = mapOf("k" to "v"))
        center.post(name = Notification.Name("other"))
        assertEquals(listOf("heard test.event", "bare"), listener.received)
        assertEquals(listOf<Any?>("v"), blocks)
        center.removeObserver(token)
        center.removeObserver(listener)
        center.post(name = name)
        assertEquals(2, listener.received.size)
        assertEquals(1, blocks.size)
    }

    @Test
    fun keyValueObservingReportsOldAndNew() {
        val target = Observed()
        val seen = ArrayList<String>()
        val options = NSKeyValueObservingOptions(NSKeyValueObservingOptions.old, NSKeyValueObservingOptions.new)
        val observation = target.observe(Observed::offset, options) { _, change ->
            seen.add("${change.oldValue?.y} -> ${change.newValue?.y}")
        }
        target.offset = CGPoint(x = 0.0, y = 5.0)
        target.offset = CGPoint(x = 0.0, y = 9.0)
        observation.invalidate()
        target.offset = CGPoint(x = 0.0, y = 11.0)
        assertEquals(listOf("0.0 -> 5.0", "5.0 -> 9.0"), seen)
        val plain = ArrayList<Any?>()
        target.observe(Observed::offset) { _, change -> plain.add(change.newValue) }
        target.offset = CGPoint(x = 1.0, y = 1.0)
        assertEquals(listOf<Any?>(null), plain)
    }

    @Test
    fun valueForKeyReadsAndWritesPrivateMembers() {
        val target = Observed()
        assertEquals("hidden", target.value(forKey = "secret"))
        assertEquals(listOf(1, 2), target.value(forKey = "list"))
        target.setValue(listOf(3), forKey = "list")
        assertEquals(listOf(3), target.value(forKey = "list"))
        target.setValue(CGPoint(x = 2.0, y = 2.0), forKey = "offset")
        assertEquals(CGPoint(x = 2.0, y = 2.0), target.offset)
    }

    @Test
    fun mirrorListsFieldsOfTheObjectAndItsSuperclasses() {
        val labels = Mirror(reflecting = Observed()).children.map { it.label }
        assertTrue(labels.containsAll(listOf("secret", "list", "offset", "observations")))
        assertEquals(true, Mirror(reflecting = Observed()).superclassMirror?.children?.any { it.label == "observations" })
    }

    @Test
    fun userDefaultsKeepsTypedValuesAndRemovesOnNull() {
        val defaults = UserDefaults.standard
        defaults.set("text", forKey = "t")
        defaults.set(true, forKey = "b")
        defaults.set(Data(listOf(1, 2)), forKey = "d")
        defaults.set(5, forKey = "i")
        assertEquals("text", defaults.string(forKey = "t"))
        assertTrue(defaults.bool(forKey = "b"))
        assertFalse(defaults.bool(forKey = "missing"))
        assertEquals(Data(listOf(1, 2)), defaults.data(forKey = "d"))
        assertEquals(5, defaults.integer(forKey = "i"))
        assertNull(defaults.string(forKey = "d"))
        assertTrue(defaults.dictionaryRepresentation().values.any { it is Data })
        defaults.set(null, forKey = "t")
        assertNull(defaults.string(forKey = "t"))
        for (key in listOf("b", "d", "i")) {
            defaults.removeObject(forKey = key)
        }
    }

    @Test
    fun bundleFindsFilesByNameAnywhereInTheIndex() {
        val root = java.nio.file.Files.createTempDirectory("bundle").toFile()
        java.io.File(root, "UIPages/Launch").mkdirs()
        java.io.File(root, "UIPages/Launch/LaunchScreenViewController.xib").writeText("<xib/>")
        java.io.File(root, "Fonts").mkdirs()
        java.io.File(root, "Fonts/pretendard-medium.ttf").writeText("font")
        val bundle = Bundle.main
        bundle.source = Foundation.android.DirectoryAssetSource(root)
        try {
            assertEquals(listOf("Fonts/pretendard-medium.ttf", "UIPages/Launch/LaunchScreenViewController.xib"), bundle.paths)
            assertEquals("/android_asset/UIPages/Launch/LaunchScreenViewController.xib", bundle.path(forResource = "LaunchScreenViewController", ofType = "xib"))
            assertNull(bundle.path(forResource = "Missing", ofType = "xib"))
            val url = bundle.url(forResource = "pretendard-medium", withExtension = "ttf")!!
            assertEquals("font", String(decoding = Data(contentsOf = url), `as` = UTF8::class))
            assertEquals("<xib/>", bundle.open(path = "UIPages/Launch/LaunchScreenViewController.xib")!!.reader().readText())
            assertNull(bundle.open(path = "nope"))
            assertTrue(Bundle(`for` = RuntimeTest::class) === bundle)
            bundle.extraInfo["Configuration"] = "Debug"
            assertEquals("Debug", bundle.`object`(forInfoDictionaryKey = "Configuration") as? String)
        } finally {
            bundle.source = null
            bundle.extraInfo.clear()
            root.deleteRecursively()
        }
    }
}
