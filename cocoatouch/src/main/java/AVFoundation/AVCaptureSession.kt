package AVFoundation

import Foundation.*
import UIKit.UIApplication
import android.os.Looper
import android.util.Rational
import android.view.Surface
import androidx.camera.core.CameraState
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt


open class AVCaptureOutput {

    internal var session: AVCaptureSession? = null
}


enum class AVCaptureVideoOrientation {
    portrait, portraitUpsideDown, landscapeRight, landscapeLeft
}


// The picture's way from the camera to an output or a preview. The picture always follows the
// screen here, so the orientation is kept but changes nothing.
class AVCaptureConnection internal constructor() {

    val isVideoOrientationSupported: Boolean = true
    var videoOrientation: AVCaptureVideoOrientation = AVCaptureVideoOrientation.portrait
}


// A camera running into a preview layer and a metadata output: CameraX behind AVCaptureSession's
// names. startRunning and stopRunning wait for the camera, as on iOS: call them off the main queue.
// A camera that cannot start, or stops by itself, posts runtimeErrorNotification with the session
// as its object. While the app is in the background the camera is closed and nothing is posted;
// it opens again when the app comes back.
class AVCaptureSession {

    private val inputList = ArrayList<AVCaptureInput>()
    private val outputList = ArrayList<AVCaptureOutput>()
    private var running: Running? = null
    internal var previewLayer: AVCaptureVideoPreviewLayer? = null

    val inputs: List<AVCaptureInput>
        get() {
            return synchronized(this) { inputList.toList() }
        }

    val outputs: List<AVCaptureOutput>
        get() {
            return synchronized(this) { outputList.toList() }
        }

    @Volatile
    var isRunning: Boolean = false
        private set

    fun canAddInput(input: AVCaptureInput): Boolean {
        return synchronized(this) { inputList.isEmpty() }
    }

    fun addInput(input: AVCaptureInput) {
        synchronized(this) { inputList.add(input) }
    }

    fun removeInput(input: AVCaptureInput) {
        synchronized(this) { inputList.remove(input) }
    }

    fun canAddOutput(output: AVCaptureOutput): Boolean {
        return synchronized(this) { !outputList.contains(output) }
    }

    fun addOutput(output: AVCaptureOutput) {
        synchronized(this) { outputList.add(output) }
        output.session = this
    }

    fun removeOutput(output: AVCaptureOutput) {
        synchronized(this) { outputList.remove(output) }
        output.session = null
    }

    fun beginConfiguration() {}

    fun commitConfiguration() {}

    fun startRunning() {
        if (isRunning) {
            return
        }
        val device = (inputs.firstOrNull() as? AVCaptureDeviceInput)?.device ?: return
        val provider = try {
            ProcessCameraProvider.getInstance(AndroidRuntime.context).get(providerTimeout, TimeUnit.SECONDS)
        } catch (error: Exception) {
            return postRuntimeError()
        }
        var isBound = false
        onMain {
            isBound = bind(provider, device = device)
        }
        isRunning = isBound
        if (!isBound) {
            postRuntimeError()
        }
    }

    fun stopRunning() {
        isRunning = false
        onMain {
            val running = this.running
            this.running = null
            running?.stop()
        }
    }

    private fun bind(provider: ProcessCameraProvider, device: AVCaptureDevice): Boolean {
        val layer = previewLayer
        val output = outputs.firstNotNullOfOrNull { it as? AVCaptureMetadataOutput }
        try {
            val group = UseCaseGroup.Builder()
            if (layer != null) {
                val preview = Preview.Builder().build()
                preview.surfaceProvider = layer.previewView.surfaceProvider
                group.addUseCase(preview)
                viewPort(of = layer)?.let { group.setViewPort(it) }
            }
            if (output != null) {
                group.addUseCase(output.makeAnalysis())
            }
            val running = Running(provider)
            val camera = provider.bindToLifecycle(running, device.selector, group.build())
            camera.cameraInfo.cameraState.observe(running) { state ->
                if (state.error?.type == CameraState.ErrorType.CRITICAL) {
                    postRuntimeError()
                }
            }
            running.start()
            this.running = running
            return true
        } catch (error: Exception) {
            return false
        }
    }

    // What the preview shows of the picture: the output reads the same part, so a code's place in
    // its frame is its place in the preview.
    private fun viewPort(of: AVCaptureVideoPreviewLayer): ViewPort? {
        val width = of.bounds.width.roundToInt()
        val height = of.bounds.height.roundToInt()
        if (width <= 0 || height <= 0 || of.videoGravity != AVLayerVideoGravity.resizeAspectFill) {
            return null
        }
        val rotation = of.previewView.display?.rotation ?: Surface.ROTATION_0
        return ViewPort.Builder(Rational(width, height), rotation).setScaleType(ViewPort.FILL_CENTER).build()
    }

    private fun postRuntimeError() {
        NotificationCenter.default.post(name = runtimeErrorNotification, `object` = this)
    }

    private fun onMain(work: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return work()
        }
        val done = CountDownLatch(1)
        DispatchQueue.main.async {
            try {
                work()
            } finally {
                done.countDown()
            }
        }
        done.await(mainTimeout, TimeUnit.SECONDS)
    }

    // What the camera is bound to while the session runs: started while the Activity is, so the
    // camera closes in the background and opens again in the foreground, and destroyed at the stop.
    private class Running(private val provider: ProcessCameraProvider) : LifecycleOwner {

        private val registry = LifecycleRegistry(this)
        private val activity = UIApplication.shared.activity
        private val follower = LifecycleEventObserver { _, _ -> follow() }

        override val lifecycle: Lifecycle
            get() {
                return registry
            }

        fun start() {
            registry.currentState = Lifecycle.State.CREATED
            if (activity == null) {
                registry.currentState = Lifecycle.State.RESUMED
                return
            }
            activity.lifecycle.addObserver(follower)
            follow()
        }

        fun stop() {
            activity?.lifecycle?.removeObserver(follower)
            provider.unbindAll()
            if (registry.currentState != Lifecycle.State.INITIALIZED) {
                registry.currentState = Lifecycle.State.DESTROYED
            }
        }

        private fun follow() {
            val state = activity?.lifecycle?.currentState ?: return
            if (state == Lifecycle.State.DESTROYED || registry.currentState == Lifecycle.State.DESTROYED) {
                return
            }
            registry.currentState = if (state.isAtLeast(Lifecycle.State.STARTED)) Lifecycle.State.RESUMED else Lifecycle.State.CREATED
        }
    }

    companion object {

        val runtimeErrorNotification = Notification.Name("AVCaptureSessionRuntimeErrorNotification")

        private const val providerTimeout: Long = 10
        private const val mainTimeout: Long = 10
    }
}
