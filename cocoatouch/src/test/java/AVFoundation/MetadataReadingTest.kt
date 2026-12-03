package AVFoundation

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test


// What AVCaptureMetadataOutput reads in a frame, with pictures ZXing itself writes: no camera.
class MetadataReadingTest {

    private val boleto = "23793381286000000003300000000001234567890123"
    private val pix = "00020126360014br.gov.bcb.pix0114+55119999999995204000053039865802BR5904Test6009Sao Paulo62070503***6304ABCD"
    private val barcodes = listOf(
        AVMetadataObject.ObjectType.interleaved2of5,
        AVMetadataObject.ObjectType.itf14,
        AVMetadataObject.ObjectType.code128,
        AVMetadataObject.ObjectType.code39,
        AVMetadataObject.ObjectType.codabar,
    )

    private class Picture(val luminance: ByteArray, val width: Int, val height: Int)

    // Black bars or modules on white, with a white border around them.
    private fun picture(text: String, format: BarcodeFormat, width: Int, height: Int): Picture {
        val matrix = MultiFormatWriter().encode(text, format, width, height)
        val border = 40
        val fullWidth = matrix.width + border * 2
        val fullHeight = matrix.height + border * 2
        val luminance = ByteArray(fullWidth * fullHeight) { -1 }
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) {
                    luminance[(y + border) * fullWidth + x + border] = 0
                }
            }
        }
        return Picture(luminance, fullWidth, fullHeight)
    }

    // The picture as a sensor turned a quarter gives it: turning it 90 degrees clockwise makes it upright.
    private fun sideways(picture: Picture): Picture {
        val turned = ByteArray(picture.luminance.size)
        for (y in 0 until picture.height) {
            for (x in 0 until picture.width) {
                turned[(picture.width - 1 - x) * picture.height + y] = picture.luminance[y * picture.width + x]
            }
        }
        return Picture(turned, picture.height, picture.width)
    }

    @Test
    fun aQrCodeIsReadWithItsTextAndItsPlace() {
        val picture = picture(pix, BarcodeFormat.QR_CODE, 400, 400)
        val found = AVCaptureMetadataOutput.read(picture.luminance, width = picture.width, height = picture.height, types = listOf(AVMetadataObject.ObjectType.qr))
        assertNotNull(found)
        assertEquals(pix, found?.stringValue)
        assertEquals(AVMetadataObject.ObjectType.qr, found?.type)
        val bounds = found!!.bounds
        assertTrue(bounds.minX > 0.0 && bounds.maxX < 1.0 && bounds.minY > 0.0 && bounds.maxY < 1.0)
        assertTrue(bounds.width > 0.3 && bounds.height > 0.3)
    }

    @Test
    fun aBoletosBarcodeIsReadWholeAsInterleaved2of5() {
        val picture = picture(boleto, BarcodeFormat.ITF, 1200, 200)
        val found = AVCaptureMetadataOutput.read(picture.luminance, width = picture.width, height = picture.height, types = barcodes)
        assertEquals(boleto, found?.stringValue)
        assertEquals(AVMetadataObject.ObjectType.interleaved2of5, found?.type)
        val bounds = found!!.bounds
        assertTrue(bounds.width > 0.5 && bounds.maxX < 1.0)
        assertTrue(bounds.height > 0.0 && bounds.height < 0.2)
    }

    @Test
    fun aSidewaysFrameIsTurnedUprightBeforeItIsRead() {
        val upright = picture(boleto, BarcodeFormat.ITF, 1200, 200)
        val sensor = sideways(upright)
        val frame = AVCaptureMetadataOutput.Frame.turned(sensor.luminance, width = sensor.width, height = sensor.height, degrees = 90)
        assertEquals(upright.width, frame.width)
        assertEquals(upright.height, frame.height)
        assertArrayEquals(upright.luminance, frame.luminance)
        val back = AVCaptureMetadataOutput.Frame.turned(frame.luminance, width = frame.width, height = frame.height, degrees = 270)
        assertArrayEquals(sensor.luminance, back.luminance)
        val twice = AVCaptureMetadataOutput.Frame.turned(AVCaptureMetadataOutput.Frame.turned(upright.luminance, width = upright.width, height = upright.height, degrees = 180).luminance, width = upright.width, height = upright.height, degrees = 180)
        assertArrayEquals(upright.luminance, twice.luminance)
        assertEquals(boleto, AVCaptureMetadataOutput.read(frame.luminance, width = frame.width, height = frame.height, types = barcodes)?.stringValue)
    }

    @Test
    fun onlyTheTypesAskedForAreRead() {
        val barcode = picture(boleto, BarcodeFormat.ITF, 1200, 200)
        assertNull(AVCaptureMetadataOutput.read(barcode.luminance, width = barcode.width, height = barcode.height, types = listOf(AVMetadataObject.ObjectType.qr)))
        val code = picture(pix, BarcodeFormat.QR_CODE, 400, 400)
        assertNull(AVCaptureMetadataOutput.read(code.luminance, width = code.width, height = code.height, types = barcodes))
        assertNull(AVCaptureMetadataOutput.read(code.luminance, width = code.width, height = code.height, types = listOf(AVMetadataObject.ObjectType.face)))
        val blank = ByteArray(300 * 300) { -1 }
        assertNull(AVCaptureMetadataOutput.read(blank, width = 300, height = 300, types = listOf(AVMetadataObject.ObjectType.qr)))
    }
}
