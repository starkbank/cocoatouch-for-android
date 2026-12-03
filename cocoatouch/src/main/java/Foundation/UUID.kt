package Foundation


class UUID private constructor(private val value: java.util.UUID) : Comparable<UUID> {

    constructor() : this(java.util.UUID.randomUUID())

    companion object {

        operator fun invoke(uuidString: String): UUID? {
            return try {
                if (uuidString.length != 36) null else UUID(java.util.UUID.fromString(uuidString))
            } catch (error: IllegalArgumentException) {
                null
            }
        }
    }

    // Upper case, as Swift writes it.
    val uuidString: String
        get() {
            return value.toString().uppercase()
        }

    override fun compareTo(other: UUID): Int {
        return value.compareTo(other.value)
    }

    override fun equals(other: Any?): Boolean {
        return other is UUID && other.value == value
    }

    override fun hashCode(): Int {
        return value.hashCode()
    }

    override fun toString(): String {
        return uuidString
    }
}
