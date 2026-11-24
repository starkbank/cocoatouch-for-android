package Foundation

import java.util.Collections


// A thread-safe map that may forget. Nothing here evicts by itself: `countLimit` drops the oldest
// entries, and memory pressure is not observed.
class NSCache<K : Any, V : Any> {

    var countLimit: Int = 0

    private val storage: MutableMap<K, V> = Collections.synchronizedMap(LinkedHashMap())

    fun `object`(forKey: K): V? {
        return storage[forKey]
    }

    fun setObject(obj: V, forKey: K) {
        synchronized(storage) {
            storage[forKey] = obj
            while (countLimit > 0 && storage.size > countLimit) {
                storage.remove(storage.keys.first())
            }
        }
    }

    fun removeObject(forKey: K) {
        storage.remove(forKey)
    }

    fun removeAllObjects() {
        storage.clear()
    }
}
