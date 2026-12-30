package UIKit.android

import Foundation.NSString
import UIKit.NSAttributedString
import UIKit.UIFont
import UIKit.UILabel
import UIKit.UINavigationController
import UIKit.size
import UIKit.UIScreen
import UIKit.UITextField
import UIKit.UITextView
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode


// Text follows the system's font size: a font's points are sp, measured, drawn and typed at the
// same size, on Android's own curve (linear on Android 13, non-linear from 14), and geometry stays
// in dp. Real text layout (native graphics), with Portuguese and Japanese text.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextScaleTest {

    private var controller: ActivityController<UIActivity>? = null
    private val texts = listOf("Transferência agendada", "お支払い金額を確認")

    @Before
    fun setUp() {
        resetProcess()
    }

    @After
    fun tearDown() {
        controller?.pause()?.stop()?.destroy()
        resetProcess()
    }

    private fun launch(metaData: Bundle = Bundle()): UIActivity {
        val launched = launchActivity(metaData = metaData)
        launched.start().resume().visible()
        controller = launched
        return launched.get()
    }

    private fun label(text: String, lines: Int = 1): UILabel {
        val label = UILabel()
        label.font = UIFont.systemFont(ofSize = 17.0)
        label.numberOfLines = lines
        label.text = text
        return label
    }

    @Test
    fun textGrowsWithTheSystemFontSizeAndGeometryDoesNot() {
        val scale = UIScreen.main.scale
        for (text in texts) {
            RuntimeEnvironment.setFontScale(1f)
            val normal = label(text).intrinsicContentSize
            RuntimeEnvironment.setFontScale(1.3f)
            val larger = label(text).intrinsicContentSize
            RuntimeEnvironment.setFontScale(2f)
            val largest = label(text).intrinsicContentSize

            assertTrue(larger.width > normal.width && larger.height > normal.height)
            assertTrue(largest.width > larger.width && largest.height > larger.height)
        }
        assertEquals(scale, UIScreen.main.scale, 0.0)
    }

    @Test
    fun atTheDefaultFontSizeTextIsItsPointSizeInDp() {
        assertEquals((13.3 * UIScreen.main.scale).toFloat(), TextRendering.textPixels(13.3), 0f)
        assertEquals(1.0, TextRendering.textScale(13.3), 0.0)
    }

    @Test
    fun aFontSizeIsAndroidsOwnSpConversion() {
        RuntimeEnvironment.setFontScale(2f)
        val metrics = RuntimeEnvironment.getApplication().resources.displayMetrics

        for (pointSize in listOf(12.0, 17.0, 30.0)) {
            val expected = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, pointSize.toFloat(), metrics)
            assertEquals(expected, TextRendering.textPixels(pointSize), 0f)
        }
        val small = TextRendering.textScale(12.0)
        val large = TextRendering.textScale(30.0)
        assertTrue(small > 1.5)
        if (Build.VERSION.SDK_INT < 34) {
            assertEquals(small, large, 0.001)
            return
        }
        // Android 14's curve: large text grows less than small text.
        assertTrue(large < small)
    }

    @Test
    fun aFontsMetricsAreThoseOfTheTextAsDrawn() {
        val font = UIFont.systemFont(ofSize = 17.0)
        val normal = font.lineHeight

        RuntimeEnvironment.setFontScale(2f)

        assertEquals(normal * TextRendering.textScale(17.0), font.lineHeight, 1e-6)
        assertEquals(TextRendering.lineHeight(font), font.ascender - font.descender, 0.05)
    }

    @Test
    fun aLabelOfSeveralLinesTakesMoreLinesInTheSameWidth() {
        val text = "Transferência agendada para a próxima segunda-feira, às nove horas da manhã"
        val normal = label(text, lines = 0).sizeThatFits(makeSize(200.0, 0.0))

        RuntimeEnvironment.setFontScale(2f)
        val largest = label(text, lines = 0).sizeThatFits(makeSize(200.0, 0.0))

        assertTrue(largest.height > normal.height * 1.5)
        assertTrue(largest.width <= 201.0)
    }

    @Test
    fun aFieldTypesAtTheSizeItsTextIsMeasuredAt() {
        RuntimeEnvironment.setFontScale(1.3f)
        val field = UITextField()
        field.font = UIFont.systemFont(ofSize = 16.0)
        val view = UITextView()
        view.font = UIFont.systemFont(ofSize = 14.0)

        assertEquals(TextRendering.textPixels(16.0), (field.widget.nativeView as TextView).textSize, 0f)
        assertEquals(TextRendering.textPixels(14.0), (view.widget.nativeView as TextView).textSize, 0f)
        assertTrue(TextRendering.textPixels(16.0) > 16.0 * UIScreen.main.scale)
    }

    @Test
    fun aChangeOfTheFontSizeMeasuresEveryScreenAgain() {
        val activity = launch()
        val under = CountingController()
        val top = CountingController()
        val underLabel = label("Saldo")
        val topLabel = label("Saldo")
        val field = UITextField()
        under.view.addSubview(underLabel)
        top.view.addSubview(topLabel)
        top.view.addSubview(field)
        val navigation = UINavigationController(rootViewController = under)
        showWindow(navigation)
        navigation.pushViewController(top, animated = false)
        idle()
        val normal = topLabel.intrinsicContentSize
        assertEquals(normal.height, underLabel.intrinsicContentSize.height, 0.0)

        RuntimeEnvironment.setFontScale(2f)
        activity.onConfigurationChanged(Configuration(RuntimeEnvironment.getApplication().resources.configuration))

        assertTrue(topLabel.intrinsicContentSize.height > normal.height)
        assertTrue(underLabel.intrinsicContentSize.height > normal.height)
        assertEquals(TextRendering.textPixels(17.0), (field.widget.nativeView as TextView).textSize, 0f)
    }

    @Test
    fun aTextShrunkToFitStillFitsWhenTheSystemEnlargesIt() {
        RuntimeEnvironment.setFontScale(2f)
        val scale = UIScreen.main.scale
        val amount = label("R$ 1.234.567,89")
        amount.adjustsFontSizeToFitWidth = true
        amount.minimumScaleFactor = 0.3
        val width = (200 * scale).toInt()
        assertTrue(amount.intrinsicContentSize.width > 200)

        val layout = amount.drawingLayout(widthPixels = width, heightPixels = (60 * scale).toInt())!!

        assertEquals(1, layout.lineCount)
        assertEquals(0, layout.getEllipsisCount(0))
        assertTrue(layout.getLineWidth(0) <= width + 1)
    }

    @Test
    fun aTextInNoWindowIsMeasuredAgainToo() {
        val activity = launch()
        val kept = label("Saldo")
        val normal = kept.intrinsicContentSize

        RuntimeEnvironment.setFontScale(2f)
        activity.onConfigurationChanged(Configuration(RuntimeEnvironment.getApplication().resources.configuration))
        val large = kept.intrinsicContentSize
        assertTrue(large.height > normal.height)

        // The Activity goes, the font size changes, another Activity comes: the label is the process's.
        controller?.pause()?.stop()?.destroy()
        RuntimeEnvironment.setFontScale(1f)
        launch()

        assertEquals(normal.height, kept.intrinsicContentSize.height, 0.0)
    }

    @Test
    fun aPageOfADocumentKeepsItsTextInDp() {
        val attributes = mapOf<NSAttributedString.Key, Any?>(NSAttributedString.Key.font to UIFont.systemFont(ofSize = 12.0))
        val normal = NSString("Comprovante").size(withAttributes = attributes)
        RuntimeEnvironment.setFontScale(2f)
        var onPage = normal.copy(width = 0.0)

        TextRendering.withoutFontScale {
            onPage = NSString("Comprovante").size(withAttributes = attributes)
        }

        assertEquals(normal.width, onPage.width, 0.0)
        assertTrue(NSString("Comprovante").size(withAttributes = attributes).width > normal.width)
    }

    @Test
    fun anAppThatSaysSoKeepsItsTextInDp() {
        val normal = label("Saldo").intrinsicContentSize
        val metaData = Bundle()
        metaData.putBoolean("UIFontScaleAllowed", false)
        launch(metaData)

        RuntimeEnvironment.setFontScale(2f)
        val kept = label("Saldo").intrinsicContentSize

        assertEquals(normal.width, kept.width, 0.0)
        assertEquals(normal.height, kept.height, 0.0)
        assertEquals(1.0, TextRendering.textScale(17.0), 0.0)
    }
}
