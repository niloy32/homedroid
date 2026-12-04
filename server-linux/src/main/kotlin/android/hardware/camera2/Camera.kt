package android.hardware.camera2

/** No cameras are exposed on Linux: IPCam and the desktop webcam are phone-only. */
class CameraManager {
    val cameraIdList: Array<String> get() = emptyArray()
}
