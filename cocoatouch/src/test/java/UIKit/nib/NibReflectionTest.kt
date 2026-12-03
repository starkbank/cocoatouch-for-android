package UIKit.nib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test


class NibReflectionTest {

    open class Base {
        private lateinit var baseLabel: String
        var setterCalls = 0

        var title: String = ""
            set(value) {
                field = value
                setterCalls += 1
            }

        fun baseLabelValue(): String {
            return baseLabel
        }
    }

    class Layer {
        var cornerRadius: Double = 0.0
        var opacity: Float = 1f
        var isHidden = false
    }

    class Owner : Base() {
        private lateinit var nameLabel: Any
        lateinit var rows: List<String>
        private var columnGap: Double = 0.0
        val layer = Layer()

        fun nameLabelValue(): Any {
            return nameLabel
        }

        fun columnGapValue(): Double {
            return columnGap
        }

        private fun close() {}

        fun dragged(sender: Any) {}
    }

    @Test
    fun writesPrivateLateinitFieldsAndSuperclassFields() {
        val owner = Owner()

        NibReflection.property(Owner::class.java, "nameLabel")!!.write(owner, "label")
        NibReflection.property(Owner::class.java, "baseLabel")!!.write(owner, "base")

        assertEquals("label", owner.nameLabelValue())
        assertEquals("base", owner.baseLabelValue())
    }

    @Test
    fun prefersTheSetterAsKeyValueCodingDoes() {
        val owner = Owner()

        NibReflection.setValue(owner, "title", "x")

        assertEquals("x", owner.title)
        assertEquals(1, owner.setterCalls)
    }

    @Test
    fun convertsNumbersAndFollowsKeyPaths() {
        val owner = Owner()

        NibReflection.setValue(owner, "layer.cornerRadius", 12)
        NibReflection.setValue(owner, "layer.opacity", 0.5)
        NibReflection.setValue(owner, "layer.hidden", true)
        NibReflection.setValue(owner, "columnGap", 8)

        assertEquals(12.0, owner.layer.cornerRadius, 0.0)
        assertEquals(0.5f, owner.layer.opacity)
        assertEquals(true, owner.layer.isHidden)
        assertEquals(8.0, owner.columnGapValue(), 0.0)
    }

    @Test
    fun adaptsValuesToThePropertyType() {
        val owner = Owner()

        NibReflection.setValue(owner, "title", 7, adapt = { value, type -> if (type == String::class.java) value.toString() else value })

        assertEquals("7", owner.title)
    }

    @Test
    fun rejectsUnknownKeysAndWrongTypes() {
        assertNull(NibReflection.property(Owner::class.java, "missing"))
        assertNull(NibReflection.property(Owner::class.java, "layer"))
        assertThrows(NoSuchElementException::class.java) { NibReflection.setValue(Owner(), "missing", 1) }
        assertThrows(IllegalArgumentException::class.java) { NibReflection.setValue(Owner(), "layer.cornerRadius", "x") }
    }

    @Test
    fun findsActionsWithOrWithoutSender() {
        assertEquals(0, NibReflection.action(Owner::class.java, "close")!!.parameterCount)
        assertEquals(1, NibReflection.action(Owner::class.java, "dragged:")!!.parameterCount)
        assertNull(NibReflection.action(Owner::class.java, "missing"))
    }

    @Test
    fun readsStoredValues() {
        val owner = Owner()
        val rows = NibReflection.property(Owner::class.java, "rows")!!

        assertNull(rows.storedValue(owner))
        assertSame(owner.layer, NibReflection.value(owner, "layer"))
    }
}
