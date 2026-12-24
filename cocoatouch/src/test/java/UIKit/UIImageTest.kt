package UIKit

import org.junit.Assert.assertEquals
import org.junit.Test


class UIImageTest {

    // An image is drawn in its whole frame, so one without alignment insets is the same image.
    @Test
    fun anImageWithoutAlignmentInsetsKeepsItsRenderingMode() {
        val image = UIImage().withRenderingMode(UIImage.RenderingMode.alwaysTemplate)
        assertEquals(UIImage.RenderingMode.alwaysTemplate, image.withAlignmentRectInsets(UIEdgeInsets.zero).renderingMode)
    }
}
