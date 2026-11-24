package UIKit.nib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test


class NibXmlReaderTest {

    @Test
    fun readsElementsAttributesAndChildrenInOrder() {
        val root = NibXmlReader.read(
            """<?xml version="1.0" encoding="UTF-8"?>
            <!-- a comment -->
            <document type="x"><objects><view id="a"/><label id='b' text="Hi"></label></objects></document>""",
            "test"
        )

        assertEquals("document", root.tag)
        assertEquals("x", root["type"])
        val objects = root.child("objects")!!
        assertEquals(listOf("view", "label"), objects.children.map { it.tag })
        assertEquals("b", objects.children[1].id)
        assertEquals("Hi", objects.children[1]["text"])
    }

    @Test
    fun decodesReferencesAndNormalisesAttributeWhitespace() {
        val root = NibXmlReader.read("<a text=\"File&apos;s &amp; &lt;x&gt; &quot;q&quot; &#10;&#x41;\" b=\"one\ntwo\"/>", "test")

        assertEquals("File's & <x> \"q\" \nA", root["text"])
        assertEquals("one two", root["b"])
    }

    @Test
    fun keepsTextAndCdata() {
        val root = NibXmlReader.read("<array><string>Pretendard-Medium</string><string><![CDATA[<raw>]]></string></array>", "test")

        assertEquals(listOf("Pretendard-Medium", "<raw>"), root.children.map { it.text })
    }

    @Test
    fun findsChildrenByKey() {
        val root = NibXmlReader.read("<label><rect key=\"frame\" x=\"1\"/><color key=\"textColor\" white=\"1\"/></label>", "test")

        assertEquals("1", root.keyed("frame")!!["x"])
        assertEquals("color", root.keyed("textColor")!!.tag)
    }

    @Test
    fun rejectsMalformedDocumentsNamingTheFile() {
        val mismatched = assertThrows(IllegalStateException::class.java) {
            NibXmlReader.read("<a>\n<b></a>", "Broken")
        }
        assertTrue(mismatched.message!!.startsWith("Broken: malformed XML at line 2"))
        assertThrows(IllegalStateException::class.java) { NibXmlReader.read("<a x=1/>", "Broken") }
        assertThrows(IllegalStateException::class.java) { NibXmlReader.read("<a>", "Broken") }
        assertThrows(IllegalStateException::class.java) { NibXmlReader.read("<a/><b/>", "Broken") }
        assertThrows(IllegalStateException::class.java) { NibXmlReader.read("<a x=\"&nope;\"/>", "Broken") }
    }
}
