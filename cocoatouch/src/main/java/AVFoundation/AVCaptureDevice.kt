package AVFoundation

import Foundation.*
import UIKit.UIApplication
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.core.content.ContextCompat


// The kind of media a device captures. Only video is here.
data class AVMediaType(val rawValue: String) {

    companion object {
        val video = AVMediaType("vide")
    }
}


// Android says only whether the camera permission is granted. One that is not may still be asked
// for (the system then shows its dialog, or answers no at once when the person refused for good),
// so anything not granted is notDetermined: requestAccess gives the final answer.
enum class AVAuthorizationStatus {
    notDetermined, restricted, denied, authorized
}


// A camera of the phone, found through Camera2's list (which opens nothing).
class AVCaptureDevice internal constructor(val position: Position) {

    enum class DeviceType {
        builtInWideAngleCamera
    }

    enum class Position {
        unspecified, back, front
    }

    enum class FocusMode {
        locked, autoFocus, continuousAutoFocus
    }

    // CameraX keeps the camera focusing by itself: the one mode there is.
    var focusMode: FocusMode = FocusMode.continuousAutoFocus

    fun isFocusModeSupported(focusMode: FocusMode): Boolean {
        return focusMode == FocusMode.continuousAutoFocus
    }

    fun lockForConfiguration() {}

    fun unlockForConfiguration() {}

    internal val selector: CameraSelector
        get() {
            return if (position == Position.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        }

    companion object {

        fun default(`for`: AVMediaType): AVCaptureDevice? {
            return default(DeviceType.builtInWideAngleCamera, `for` = `for`, position = Position.back)
                ?: default(DeviceType.builtInWideAngleCamera, `for` = `for`, position = Position.front)
        }

        @Suppress("UNUSED_PARAMETER")
        fun default(deviceType: DeviceType, `for`: AVMediaType, position: Position): AVCaptureDevice? {
            if (`for` != AVMediaType.video) {
                return null
            }
            val wanted = if (position == Position.front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
            val manager = AndroidRuntime.context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
            val facings = try {
                manager.cameraIdList.map { manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) }
            } catch (error: Exception) {
                listOf()
            }
            if (!facings.contains(wanted)) {
                return null
            }
            return AVCaptureDevice(position = if (position == Position.front) Position.front else Position.back)
        }

        @Suppress("UNUSED_PARAMETER")
        fun authorizationStatus(`for`: AVMediaType): AVAuthorizationStatus {
            val granted = ContextCompat.checkSelfPermission(AndroidRuntime.context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            return if (granted) AVAuthorizationStatus.authorized else AVAuthorizationStatus.notDetermined
        }

        // Asks the person for the camera, from the main queue. The handler is called once, on the
        // main queue: with no Activity to ask through, the answer is no.
        @Suppress("UNUSED_PARAMETER")
        fun requestAccess(`for`: AVMediaType, completionHandler: (Boolean) -> Unit) {
            val activity = UIApplication.shared.activity
            if (activity == null) {
                return DispatchQueue.main.async { completionHandler(false) }
            }
            lateinit var launcher: ActivityResultLauncher<String>
            launcher = activity.activityResultRegistry.register("AVCaptureDevice." + UUID().uuidString, ActivityResultContracts.RequestPermission()) { granted ->
                launcher.unregister()
                completionHandler(granted)
            }
            launcher.launch(Manifest.permission.CAMERA)
        }
    }
}


open class AVCaptureInput


class AVCaptureDeviceInput(val device: AVCaptureDevice) : AVCaptureInput()
