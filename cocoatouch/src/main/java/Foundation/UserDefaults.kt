package Foundation

import android.content.Context
import android.content.SharedPreferences


// Small settings over SharedPreferences. Each value is stored as text with a one-letter type
// ("s:", "b:", "i:", "d:", "x:" for Data as base64) so it reads back as what was written.
// Without an Android context (a plain JVM test) it keeps them in memory.
class UserDefaults private constructor() {

    companion object {
        val standard = UserDefaults()
    }

    private val memory = LinkedHashMap<String, String>()

    private val preferences: SharedPreferences?
        get() {
            if (!AndroidRuntime.isConfigured) {
                return null
            }
            return AndroidRuntime.context.getSharedPreferences("Foundation.UserDefaults", Context.MODE_PRIVATE)
        }

    // A nil value removes the item.
    fun set(value: Any?, forKey: String) {
        if (value == null) {
            removeObject(forKey)
            return
        }
        val encoded = when (value) {
            is String -> "s:$value"
            is Boolean -> "b:$value"
            is Int, is Long -> "i:$value"
            is Number -> "d:${value.toDouble()}"
            is Data -> "x:${value.base64EncodedString()}"
            else -> throw IllegalArgumentException("UserDefaults cannot keep a ${value.javaClass.name}")
        }
        val store = preferences
        if (store == null) {
            synchronized(memory) { memory[forKey] = encoded }
            return
        }
        store.edit().putString(forKey, encoded).apply()
    }

    fun removeObject(forKey: String) {
        val store = preferences
        if (store == null) {
            synchronized(memory) { memory.remove(forKey) }
            return
        }
        store.edit().remove(forKey).apply()
    }

    fun `object`(forKey: String): Any? {
        return decode(raw(forKey))
    }

    fun string(forKey: String): String? {
        return `object`(forKey) as? String
    }

    // False for a key that is not there, as Swift.
    fun bool(forKey: String): Boolean {
        return `object`(forKey) as? Boolean ?: false
    }

    fun integer(forKey: String): Int {
        return (`object`(forKey) as? Number)?.toInt() ?: 0
    }

    fun double(forKey: String): Double {
        return (`object`(forKey) as? Number)?.toDouble() ?: 0.0
    }

    fun data(forKey: String): Data? {
        return `object`(forKey) as? Data
    }

    fun dictionaryRepresentation(): Map<String, Any?> {
        val store = preferences
        val raw: Map<String, String?> = if (store == null) synchronized(memory) { LinkedHashMap(memory) } else store.all.mapValues { it as? String }
        return raw.mapValues { decode(it) }
    }

    private fun raw(forKey: String): String? {
        val store = preferences ?: return synchronized(memory) { memory[forKey] }
        return store.getString(forKey, null)
    }

    private fun decode(encoded: String?): Any? {
        if (encoded == null || encoded.length < 2) {
            return null
        }
        val body = encoded.substring(2)
        return when (encoded[0]) {
            's' -> body
            'b' -> body == "true"
            'i' -> body.toLongOrNull()?.let { if (it >= Int.MIN_VALUE && it <= Int.MAX_VALUE) it.toInt() else it }
            'd' -> body.toDoubleOrNull()
            'x' -> Data(base64Encoded = body)
            else -> null
        }
    }
}
