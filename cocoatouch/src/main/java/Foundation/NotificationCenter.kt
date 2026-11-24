package Foundation

import java.lang.ref.WeakReference


class Notification(
    val name: Name,
    val `object`: Any? = null,
    val userInfo: Map<Any, Any?>? = null
) {

    data class Name(val rawValue: String)
}


// Observers by selector are held weakly, as on iOS: an observer that is gone is not called.
class NotificationCenter {

    companion object {
        val default = NotificationCenter()
    }

    private class Registration(
        val observer: WeakReference<Any>?,
        val token: Any?,
        val selector: Selector?,
        val name: Notification.Name?,
        val source: Any?,
        val block: ((Notification) -> Unit)?
    )

    private val registrations = ArrayList<Registration>()

    fun addObserver(observer: Any, selector: Selector, name: Notification.Name?, `object`: Any?) {
        synchronized(registrations) {
            registrations.add(Registration(WeakReference(observer), null, selector, name, `object`, null))
        }
    }

    // The token it returns is what `removeObserver` takes.
    fun addObserver(forName: Notification.Name?, `object`: Any?, queue: Any?, using: (Notification) -> Unit): Any {
        val token = Any()
        synchronized(registrations) {
            registrations.add(Registration(null, token, null, forName, `object`, using))
        }
        return token
    }

    fun removeObserver(observer: Any) {
        synchronized(registrations) {
            registrations.removeAll { it.token === observer || it.observer?.get() === observer }
        }
    }

    fun removeObserver(observer: Any, name: Notification.Name?, `object`: Any?) {
        synchronized(registrations) {
            registrations.removeAll {
                (it.token === observer || it.observer?.get() === observer) && (name == null || it.name == name) && (`object` == null || it.source === `object`)
            }
        }
    }

    fun post(name: Notification.Name, `object`: Any? = null, userInfo: Map<Any, Any?>? = null) {
        post(Notification(name, `object`, userInfo))
    }

    fun post(notification: Notification) {
        val targets = synchronized(registrations) {
            registrations.removeAll { it.observer != null && it.observer.get() == null }
            registrations.filter {
                (it.name == null || it.name == notification.name) && (it.source == null || it.source === notification.`object`)
            }
        }
        for (target in targets) {
            if (target.block != null) {
                target.block.invoke(notification)
                continue
            }
            val observer = target.observer?.get() ?: continue
            target.selector!!.send(observer, notification)
        }
    }
}
