package Foundation

import Foundation.android.AssetSource
import Foundation.android.AndroidAssetSource
import kotlin.reflect.KClass


// The app's resources: on Android the APK's assets, listed by the asset `Bundle.index` (one
// relative path per line). Every class is in the one main bundle, so `Bundle(for: X::class)` is it.
class Bundle private constructor() {

    companion object {

        val main = Bundle()

        operator fun invoke(`for`: KClass<*>): Bundle {
            return main
        }

        private const val assetScheme = "file:///android_asset/"
        private const val androidNamespace = "http://schemas.android.com/apk/res/android"

        // The asset path behind an address `Bundle.url(forResource:)` gave, or null for any other URL.
        internal fun assetPath(url: URL): String? {
            return if (url.absoluteString.startsWith(assetScheme)) URL.percentDecode(url.absoluteString.removePrefix(assetScheme)) else null
        }
    }

    // Where the files come from: the APK's assets unless a test installs another (a folder).
    var source: AssetSource? = null

    // Entries the Android side adds to the info dictionary (the app layer or a test).
    val extraInfo: MutableMap<String, Any?> = LinkedHashMap()

    // The APK's source and the index of its files by name, made once per context (a test gets a new
    // Application) instead of at every lookup.
    @Volatile
    private var androidAssets: AndroidAssetSource? = null
    @Volatile
    private var fileIndex: FileIndex? = null

    private val assets: AssetSource?
        get() {
            val installed = source
            if (installed != null) {
                return installed
            }
            if (!AndroidRuntime.isConfigured) {
                return null
            }
            val context = AndroidRuntime.context
            val cached = androidAssets
            if (cached != null && cached.context === context) {
                return cached
            }
            val made = AndroidAssetSource(context)
            androidAssets = made
            return made
        }

    val paths: List<String>
        get() {
            val current = assets ?: return listOf()
            return current.paths
        }

    val bundleIdentifier: String?
        get() {
            return if (AndroidRuntime.isConfigured) AndroidRuntime.context.packageName else extraInfo["CFBundleIdentifier"] as? String
        }

    // The keys the app reads: CFBundleShortVersionString and CFBundleVersion from the package, the
    // CFBundleIdentifier, and `Configuration` from the application's BuildConfig.CONFIGURATION.
    val infoDictionary: Map<String, Any?>?
        get() {
            val result = LinkedHashMap<String, Any?>()
            if (AndroidRuntime.isConfigured) {
                result.putAll(androidInfo())
            }
            result.putAll(extraInfo)
            return result
        }

    fun `object`(forInfoDictionaryKey: String): Any? {
        return infoDictionary?.get(forInfoDictionaryKey)
    }

    fun open(path: String): java.io.InputStream? {
        return assets?.open(path)
    }

    fun path(forResource: String?, ofType: String?): String? {
        val found = find(forResource, ofType) ?: return null
        return "/android_asset/$found"
    }

    fun url(forResource: String?, withExtension: String?): URL? {
        val found = find(forResource, withExtension) ?: return null
        return URL(string = assetScheme + URL.percentEncode(found, "/-._~"))
    }

    // A file by name anywhere in the bundle: the shortest path wins, then the first in the index.
    private fun find(name: String?, extension: String?): String? {
        if (name == null) {
            return null
        }
        val current = assets ?: return null
        val fileName = if (extension.isNullOrEmpty()) name else "$name.$extension"
        if (fileName.contains('/')) {
            return current.paths.filter { it == fileName || it.endsWith("/$fileName") }.minByOrNull { it.length }
        }
        return index(of = current).pathByFileName[fileName]
    }

    private fun index(of: AssetSource): FileIndex {
        val cached = fileIndex
        if (cached != null && cached.source === of) {
            return cached
        }
        val pathByFileName = HashMap<String, String>()
        for (path in of.paths) {
            val fileName = path.substringAfterLast('/')
            val known = pathByFileName[fileName]
            if (known == null || path.length < known.length) {
                pathByFileName[fileName] = path
            }
        }
        val made = FileIndex(of, pathByFileName)
        fileIndex = made
        return made
    }

    private class FileIndex(val source: AssetSource, val pathByFileName: Map<String, String>)

    @Suppress("DEPRECATION")
    private fun androidInfo(): Map<String, Any?> {
        val context = AndroidRuntime.context
        val result = LinkedHashMap<String, Any?>()
        result["CFBundleIdentifier"] = context.packageName
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            result["CFBundleShortVersionString"] = info.versionName
            result["CFBundleVersion"] = info.versionCode.toString()
        } catch (error: Exception) {
            // A context without a package manager (a test double) has no version to give.
        }
        val configuration = buildConfigurationOf(context.packageName)
        if (configuration != null) {
            result["Configuration"] = configuration
        }
        result["LSApplicationQueriesSchemes"] = queriedPackages(context)
        val iconName = iconName(context)
        if (iconName != null) {
            result["CFBundleIcons"] = mapOf("CFBundlePrimaryIcon" to mapOf("CFBundleIconName" to iconName, "CFBundleIconFiles" to listOf(iconName)))
        }
        return result
    }

    // Info.plist's CFBundleIcons names the app icon of the asset catalog the build chose
    // (ASSETCATALOG_COMPILER_APPICON_NAME); here the application's meta-data `CFBundleIconName` does.
    private fun iconName(context: android.content.Context): String? {
        return try {
            val flags = android.content.pm.PackageManager.GET_META_DATA
            context.packageManager.getApplicationInfo(context.packageName, flags).metaData?.getString("CFBundleIconName")
        } catch (error: Exception) {
            null
        }
    }

    // Info.plist's LSApplicationQueriesSchemes lists the apps iOS lets this one ask about, by scheme;
    // the manifest's <queries> lists those Android lets it ask about, by package: that list stands
    // for the key. Read once per context from the installed manifest.
    @Volatile
    private var queries: Pair<android.content.Context, List<String>>? = null

    private fun queriedPackages(context: android.content.Context): List<String> {
        val cached = queries
        if (cached != null && cached.first === context) {
            return cached.second
        }
        val packages = ArrayList<String>()
        try {
            // A context without the APK (a test double under a plain JVM) has no assets: nothing declared.
            val parser = context.assets?.openXmlResourceParser("AndroidManifest.xml") ?: return packages
            var depth = 0
            var queriesDepth = -1
            while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == org.xmlpull.v1.XmlPullParser.END_TAG) {
                    if (depth == queriesDepth) {
                        queriesDepth = -1
                    }
                    depth -= 1
                    continue
                }
                if (parser.eventType != org.xmlpull.v1.XmlPullParser.START_TAG) {
                    continue
                }
                depth += 1
                if (parser.name == "queries") {
                    queriesDepth = depth
                    continue
                }
                if (queriesDepth >= 0 && depth == queriesDepth + 1 && parser.name == "package") {
                    parser.getAttributeValue(androidNamespace, "name")?.let { packages.add(it) }
                }
            }
            parser.close()
        } catch (error: java.io.IOException) {
            // An APK without a manifest to read declares nothing.
        } catch (error: org.xmlpull.v1.XmlPullParserException) {
            // Nor does one that cannot be parsed.
        }
        queries = Pair(context, packages)
        return packages
    }

    // The application id carries a flavor suffix ("com.starkbank.android.dev") that the BuildConfig's
    // package ("com.starkbank.android") does not: drop segments until the class is found.
    private fun buildConfigurationOf(packageName: String): String? {
        var name = packageName
        while (name.contains('.')) {
            try {
                return Class.forName("$name.BuildConfig").getField("CONFIGURATION").get(null) as? String
            } catch (error: ReflectiveOperationException) {
                name = name.substringBeforeLast('.')
            }
        }
        return null
    }
}
