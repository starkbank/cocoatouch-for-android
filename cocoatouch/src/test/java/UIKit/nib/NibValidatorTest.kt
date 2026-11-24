package UIKit.nib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File


class NibValidatorTest {

    open class FakeView

    class FakeLabel : FakeView()

    class FakeButton : FakeView()

    class CardView : FakeView() {
        private lateinit var titleLabel: FakeLabel
        lateinit var rows: List<FakeView>

        fun close() {}
    }

    private val classes = mapOf(
        "CardView" to CardView::class.java,
        "UIView" to FakeView::class.java,
        "UILabel" to FakeLabel::class.java,
        "UIButton" to FakeButton::class.java
    )

    private fun xib(objects: String): String {
        return """<?xml version="1.0" encoding="UTF-8"?>
            <document type="com.apple.InterfaceBuilder3.CocoaTouch.XIB" version="3.0">
                <objects>
                    <placeholder placeholderIdentifier="IBFilesOwner" id="-1" userLabel="File's Owner" customClass="CardView"/>
                    <placeholder placeholderIdentifier="IBFirstResponder" id="-2" customClass="UIResponder"/>
                    $objects
                </objects>
            </document>"""
    }

    @Test
    fun acceptsWhatTheBuilderReads() {
        val text = xib(
            """<view contentMode="scaleToFill" id="v1" userLabel="contentView">
                <rect key="frame" x="0.0" y="0.0" width="100" height="50"/>
                <autoresizingMask key="autoresizingMask" widthSizable="YES" heightSizable="YES"/>
                <subviews>
                    <label text="Hi" textAlignment="natural" lineBreakMode="tailTruncation" translatesAutoresizingMaskIntoConstraints="NO" id="l1">
                        <fontDescription key="fontDescription" name="Pretendard-Medium" family="Pretendard Medium" pointSize="16"/>
                        <color key="textColor" red="0.05" green="0.07" blue="0.12" alpha="1" colorSpace="custom" customColorSpace="sRGB"/>
                        <nil key="highlightedColor"/>
                    </label>
                    <button id="b1"><state key="normal" title="Button"/>
                        <connections><action selector="close" destination="-1" eventType="touchUpInside" id="a1"/></connections>
                    </button>
                </subviews>
                <constraints>
                    <constraint firstItem="l1" firstAttribute="leading" secondItem="v1" secondAttribute="leading" constant="16" id="c1"/>
                    <constraint firstAttribute="width" secondItem="l1" secondAttribute="height" multiplier="18:11" id="c2"/>
                </constraints>
            </view>"""
        ).replace(
            "customClass=\"CardView\"/>",
            "customClass=\"CardView\"><connections><outlet property=\"titleLabel\" destination=\"l1\" id=\"o1\"/>" +
                "<outletCollection property=\"rows\" destination=\"v1\" appends=\"YES\" collectionClass=\"NSMutableArray\" id=\"o2\"/></connections></placeholder>"
        )

        assertEquals(listOf<String>(), NibValidator.validate(text) { classes[it] })
    }

    // What Xcode writes since every constraint lives in the xib: the root's keyboard guide as its own
    // element, a character-wrapped label, a custom button, a configuration's title line break, an inline
    // date picker, tags, a baseline stack, a priority on an image view and a number runtime attribute.
    @Test
    fun acceptsTheConstructsOfXibsThatHoldEveryConstraint() {
        val text = xib(
            """<view contentMode="scaleToFill" id="v1" tag="3">
                <subviews>
                    <label text="1234" lineBreakMode="characterWrap" numberOfLines="0" translatesAutoresizingMaskIntoConstraints="NO" id="l1"/>
                    <button buttonType="custom" lineBreakMode="tailTruncation" id="b1"/>
                    <button lineBreakMode="tailTruncation" id="b2">
                        <buttonConfiguration key="configuration" style="plain" title="Copy" imagePlacement="top" titleLineBreakMode="tailTruncation"/>
                    </button>
                    <datePicker datePickerMode="date" style="inline" translatesAutoresizingMaskIntoConstraints="NO" id="d1"/>
                    <stackView alignment="firstBaseline" tag="7" id="s1"/>
                    <imageView horizontalCompressionResistancePriority="1000" id="i1"/>
                    <view id="r1">
                        <userDefinedRuntimeAttributes>
                            <userDefinedRuntimeAttribute type="number" keyPath="fixedRadius"><real key="value" value="4"/></userDefinedRuntimeAttribute>
                        </userDefinedRuntimeAttributes>
                    </view>
                </subviews>
                <viewLayoutGuide key="safeArea" id="g1"/>
                <keyboardLayoutGuide key="keyboard" id="g2"/>
                <constraints>
                    <constraint firstItem="d1" firstAttribute="bottom" secondItem="g2" secondAttribute="top" constant="-8" id="c1"/>
                </constraints>
            </view>"""
        )

        val problems = NibValidator.validate(text) { classes[it] ?: FakeView::class.java }

        assertEquals(listOf<String>(), problems)
    }

    @Test
    fun reportsUnsupportedElementsAttributesValuesAndKeys() {
        val text = xib(
            """<view id="v1" frobnicate="YES" contentMode="sideways">
                <slider id="s1"/>
                <color key="textColor" white="1" alpha="1" colorSpace="custom" customColorSpace="genericGamma22GrayColorSpace"/>
                <constraints><constraint firstAttribute="width" multiplier="1:0" id="c1"/></constraints>
            </view>"""
        )

        val problems = NibValidator.validate(text) { classes[it] }

        assertEquals(
            listOf(
                "unsupported attribute view.frobnicate at <view> id=\"v1\"",
                "unsupported value view.contentMode=\"sideways\" at <view> id=\"v1\"",
                "unsupported element <slider> in <view> at <slider> id=\"s1\"",
                "unsupported key <color key=\"textColor\"> in <view> at <view> id=\"v1\"",
                "unsupported value constraint.multiplier=\"1:0\" at <constraint> id=\"c1\""
            ),
            problems
        )
    }

    @Test
    fun reportsNamesThatDoNotResolve() {
        val text = xib(
            """<view id="v1" customClass="MissingView"/>
            <label id="l1"/>
            <button id="b1">
                <connections><action selector="open:" destination="-1" eventType="touchUpInside" id="a1"/></connections>
            </button>"""
        ).replace(
            "customClass=\"CardView\"/>",
            "customClass=\"CardView\"><connections><outlet property=\"subtitleLabel\" destination=\"l1\" id=\"o1\"/>" +
                "<outlet property=\"titleLabel\" destination=\"b1\" id=\"o2\"/></connections></placeholder>"
        )

        val problems = NibValidator.validate(text) { classes[it] }

        assertEquals(
            listOf(
                "unresolved class MissingView at <view> id=\"v1\"",
                "unresolved outlet CardView.subtitleLabel at <placeholder> id=\"-1\" (File's Owner)",
                "unresolved outlet CardView.titleLabel: FakeLabel cannot hold FakeButton at <placeholder> id=\"-1\" (File's Owner)",
                "unresolved action CardView.open: at <button> id=\"b1\""
            ),
            problems
        )
    }

    @Test
    fun reportsMalformedXml() {
        val problems = NibValidator.validate("<document>") { null }

        assertEquals(1, problems.size)
        assertTrue(problems[0].startsWith("malformed: "))
    }

    @Test
    fun parsesMultipliers() {
        assertEquals(0.5, NibText.multiplier("0.5")!!, 0.0)
        assertEquals(18.0 / 11.0, NibText.multiplier("18:11")!!, 1e-12)
        assertEquals(null, NibText.multiplier("a:b"))
    }

    // Every xib of the app must be read completely by the builder. Classes are another module's,
    // so only the vocabulary is checked here.
    @Test
    fun readsEveryXibOfTheApp() {
        val root = File(System.getProperty("stark.xibRoot") ?: "../Stark")
        val xibs = root.walkTopDown().filter { it.isFile && it.extension == "xib" }.sortedBy { it.path }.toList()
        assertTrue("no xib under ${root.absolutePath}", xibs.isNotEmpty())

        val problems = xibs.flatMap { xib ->
            NibValidator.validate(xib.readText()) { null }
                .filter { !it.startsWith("unresolved") }
                .map { "${xib.relativeTo(root)}: ${it}" }
        }

        assertEquals("", problems.joinToString("\n"))
    }
}
