package AVFoundation

import Foundation.*
import android.graphics.Rect
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min


// Something found in a frame. `bounds` is where, as a share (0 to 1) of what the preview shows,
// from its top left corner: AVCaptureVideoPreviewLayer.transformedMetadataObject(for:) gives it in
// the layer's points.
open class AVMetadataObject internal constructor(val type: ObjectType, val bounds: CGRect) {

    data class ObjectType(val rawValue: String) {

        companion object {
            val qr = ObjectType("org.iso.QRCode")
            val interleaved2of5 = ObjectType("org.ansi.Interleaved2of5")
            val itf14 = ObjectType("org.gs1.ITF14")
            val code128 = ObjectType("org.iso.Code128")
            val code39 = ObjectType("org.iso.Code39")
            val codabar = ObjectType("Codabar")
            val ean13 = ObjectType("org.gs1.EAN-13")
            val face = ObjectType("face")
        }
    }
}


class AVMetadataMachineReadableCodeObject internal constructor(
    type: ObjectType,
    bounds: CGRect,
    val stringValue: String?
) : AVMetadataObject(type, bounds)


interface AVCaptureMetadataOutputObjectsDelegate {

    fun metadataOutput(output: AVCaptureMetadataOutput, didOutput: List<AVMetadataObject>, from: AVCaptureConnection)
}


// Reads the codes of each frame (ZXing, on the phone) and hands them to its delegate on the
// delegate's queue. A frame is read as the preview shows it, upright, so a barcode lying across
// the screen is found whatever way the camera's sensor is turned.
class AVCaptureMetadataOutput : AVCaptureOutput() {

    @Volatile
    var metadataObjectTypes: List<AVMetadataObject.ObjectType> = listOf()

    @Volatile
    private var objectsDelegate: AVCaptureMetadataOutputObjectsDelegate? = null

    @Volatile
    private var objectsQueue: DispatchQueue? = null

    private val connection = AVCaptureConnection()

    // What this output can read, once it is in a session with a camera.
    val availableMetadataObjectTypes: List<AVMetadataObject.ObjectType>
        get() {
            if (session?.inputs?.isEmpty() != false) {
                return listOf()
            }
            return formats.keys.toList()
        }

    fun setMetadataObjectsDelegate(objectsDelegate: AVCaptureMetadataOutputObjectsDelegate?, queue: DispatchQueue?) {
        this.objectsDelegate = objectsDelegate
        this.objectsQueue = queue
    }

    // A QR code is read in a small picture. A long barcode (a boleto's has 405 bars and spaces wide)
    // needs about two pixels for its thinnest bar, so its frames are as large as 2560 x 1440 where the
    // camera gives them, at a lower rate.
    internal fun makeAnalysis(): ImageAnalysis {
        val readsBarcodes = metadataObjectTypes.any { it != AVMetadataObject.ObjectType.qr }
        val wanted = if (readsBarcodes) android.util.Size(2560, 1440) else android.util.Size(1280, 720)
        val resolution = ResolutionSelector.Builder()
            .setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
            .setResolutionStrategy(ResolutionStrategy(wanted, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(resolution)
            .build()
        analysis.setAnalyzer(executor) { image ->
            try {
                read(image)
            } finally {
                image.close()
            }
        }
        return analysis
    }

    private fun read(image: ImageProxy) {
        val delegate = objectsDelegate ?: return
        val queue = objectsQueue ?: return
        val types = metadataObjectTypes
        if (types.isEmpty()) {
            return
        }
        val frame = Frame.upright(image) ?: return
        val found = read(frame.luminance, width = frame.width, height = frame.height, types = types) ?: return
        queue.async {
            delegate.metadataOutput(this, didOutput = listOf(found), from = connection)
        }
    }

    // The part of a frame the preview shows, turned upright: one byte of brightness per pixel.
    internal class Frame(val luminance: ByteArray, val width: Int, val height: Int) {

        companion object {

            fun upright(image: ImageProxy): Frame? {
                val plane = image.planes.firstOrNull() ?: return null
                val crop = Rect(image.cropRect)
                if (!crop.intersect(0, 0, image.width, image.height) || crop.isEmpty) {
                    return null
                }
                val buffer = plane.buffer
                val rows = ByteArray(crop.width() * crop.height())
                val row = ByteArray(crop.width())
                for (y in 0 until crop.height()) {
                    val start = (crop.top + y) * plane.rowStride + crop.left * plane.pixelStride
                    if (plane.pixelStride == 1) {
                        buffer.position(start)
                        buffer.get(rows, y * crop.width(), crop.width())
                        continue
                    }
                    for (x in 0 until crop.width()) {
                        row[x] = buffer.get(start + x * plane.pixelStride)
                    }
                    System.arraycopy(row, 0, rows, y * crop.width(), crop.width())
                }
                return turned(rows, width = crop.width(), height = crop.height(), degrees = image.imageInfo.rotationDegrees)
            }

            // Turns the picture clockwise by degrees (0, 90, 180 or 270): what makes it upright.
            fun turned(luminance: ByteArray, width: Int, height: Int, degrees: Int): Frame {
                val quarter = ((degrees % 360) + 360) % 360 / 90
                if (quarter == 0) {
                    return Frame(luminance, width, height)
                }
                val turned = ByteArray(luminance.size)
                val isSideways = quarter == 1 || quarter == 3
                val newWidth = if (isSideways) height else width
                val newHeight = if (isSideways) width else height
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val newX = when (quarter) {
                            1 -> height - 1 - y
                            2 -> width - 1 - x
                            else -> y
                        }
                        val newY = when (quarter) {
                            1 -> x
                            2 -> height - 1 - y
                            else -> width - 1 - x
                        }
                        turned[newY * newWidth + newX] = luminance[y * width + x]
                    }
                }
                return Frame(turned, newWidth, newHeight)
            }
        }
    }

    internal companion object {

        private val executor = Executors.newSingleThreadExecutor()

        private val formats: Map<AVMetadataObject.ObjectType, BarcodeFormat> = linkedMapOf(
            AVMetadataObject.ObjectType.qr to BarcodeFormat.QR_CODE,
            AVMetadataObject.ObjectType.interleaved2of5 to BarcodeFormat.ITF,
            AVMetadataObject.ObjectType.itf14 to BarcodeFormat.ITF,
            AVMetadataObject.ObjectType.code128 to BarcodeFormat.CODE_128,
            AVMetadataObject.ObjectType.code39 to BarcodeFormat.CODE_39,
            AVMetadataObject.ObjectType.codabar to BarcodeFormat.CODABAR,
            AVMetadataObject.ObjectType.ean13 to BarcodeFormat.EAN_13,
        )

        // A barcode's reading is a line across it: its bounds get this share of the height, around the line.
        private const val lineHeight = 0.04

        // The first code of one of types in an upright picture, or null.
        fun read(luminance: ByteArray, width: Int, height: Int, types: List<AVMetadataObject.ObjectType>): AVMetadataMachineReadableCodeObject? {
            val wanted = types.mapNotNull { formats[it] }.distinct()
            if (wanted.isEmpty()) {
                return null
            }
            val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java)
            hints[DecodeHintType.POSSIBLE_FORMATS] = wanted
            hints[DecodeHintType.TRY_HARDER] = true
            val source = PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false)
            val result = try {
                MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), hints)
            } catch (error: NotFoundException) {
                return null
            } catch (error: RuntimeException) {
                return null
            }
            val points = result.resultPoints?.filterNotNull() ?: listOf()
            var bounds = CGRect(x = 0.0, y = 0.0, width = 1.0, height = 1.0)
            if (!points.isEmpty()) {
                val left = points.minOf { it.x } / width.toDouble()
                val right = points.maxOf { it.x } / width.toDouble()
                val top = points.minOf { it.y } / height.toDouble()
                val bottom = points.maxOf { it.y } / height.toDouble()
                val spread = if (result.barcodeFormat == BarcodeFormat.QR_CODE) 0.0 else lineHeight / 2
                val y = max(0.0, top - spread)
                bounds = CGRect(x = left, y = y, width = right - left, height = min(1.0, bottom + spread) - y)
            }
            return AVMetadataMachineReadableCodeObject(type = type(of = result.barcodeFormat, text = result.text, types = types), bounds = bounds, stringValue = result.text)
        }

        private fun type(of: BarcodeFormat, text: String, types: List<AVMetadataObject.ObjectType>): AVMetadataObject.ObjectType {
            if (of == BarcodeFormat.ITF) {
                val isCarton = text.length == 14 && types.contains(AVMetadataObject.ObjectType.itf14)
                return if (isCarton || !types.contains(AVMetadataObject.ObjectType.interleaved2of5)) AVMetadataObject.ObjectType.itf14 else AVMetadataObject.ObjectType.interleaved2of5
            }
            return formats.entries.firstOrNull { it.value == of }?.key ?: AVMetadataObject.ObjectType(of.name)
        }
    }
}
