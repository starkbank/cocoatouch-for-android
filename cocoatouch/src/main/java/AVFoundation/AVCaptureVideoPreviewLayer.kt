package AVFoundation

import Foundation.*
import UIKit.CALayer
import UIKit.UIApplication
import UIKit.UIView
import androidx.camera.view.PreviewView


data class AVLayerVideoGravity(val rawValue: String) {

    companion object {
        val resizeAspect = AVLayerVideoGravity("AVLayerVideoGravityResizeAspect")
        val resizeAspectFill = AVLayerVideoGravity("AVLayerVideoGravityResizeAspectFill")
        val resize = AVLayerVideoGravity("AVLayerVideoGravityResize")
    }
}


// The camera's picture as a layer: CameraX's PreviewView, put in the view whose layer this one is
// added to, filling it, under that view's subviews. The Android view is made only when the layer
// is first shown or its session first runs.
class AVCaptureVideoPreviewLayer(session: AVCaptureSession) : CALayer() {

    var session: AVCaptureSession? = session
        set(value) {
            field?.previewLayer = null
            field = value
            value?.previewLayer = this
        }

    var videoGravity: AVLayerVideoGravity = AVLayerVideoGravity.resizeAspect
        set(value) {
            field = value
            if (isViewMade) {
                previewView.scaleType = scaleType(of = value)
            }
        }

    val connection: AVCaptureConnection? = AVCaptureConnection()

    private var isViewMade = false
    private var host: UIView? = null

    internal val previewView: PreviewView by lazy {
        val view = PreviewView(UIApplication.shared.activity ?: AndroidRuntime.context)
        view.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        view.scaleType = scaleType(of = videoGravity)
        isViewMade = true
        view
    }

    init {
        session.previewLayer = this
    }

    // A metadata object with its bounds in this layer's points.
    fun transformedMetadataObject(`for`: AVMetadataObject): AVMetadataObject? {
        val found = `for`
        val size = bounds.size
        val placed = CGRect(
            x = found.bounds.minX * size.width,
            y = found.bounds.minY * size.height,
            width = found.bounds.width * size.width,
            height = found.bounds.height * size.height
        )
        if (found is AVMetadataMachineReadableCodeObject) {
            return AVMetadataMachineReadableCodeObject(type = found.type, bounds = placed, stringValue = found.stringValue)
        }
        return AVMetadataObject(type = found.type, bounds = placed)
    }

    override fun didMoveToSuperlayer() {
        val next = superlayer?.view
        if (next === host) {
            return
        }
        host?.widget?.removeNativeView()
        host = next
        next?.widget?.installNativeView(previewView)
    }

    private fun scaleType(of: AVLayerVideoGravity): PreviewView.ScaleType {
        if (of == AVLayerVideoGravity.resizeAspectFill) {
            return PreviewView.ScaleType.FILL_CENTER
        }
        return PreviewView.ScaleType.FIT_CENTER
    }
}
