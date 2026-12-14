package io.github.chenfish666.podspanel.service

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor

/**
 * Tells the service when a call starts or ends, and where the call's sound goes.
 *
 * Android 12 and later report both as they happen; on older versions the service checks the
 * audio mode on its regular tick instead.
 */
class CallMonitor(
    private val audio: AudioManager,
    private val executor: Executor,
    private val onModeChanged: () -> Unit,
    private val onCallDeviceChanged: (AudioDeviceInfo?) -> Unit,
) {

    private var listeners: Any? = null

    fun start() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && listeners == null) {
            listeners = Api31.register(audio, executor, onModeChanged, onCallDeviceChanged)
        }
    }

    fun stop() {
        val registered = listeners ?: return
        listeners = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Api31.unregister(audio, registered)
    }

    /** Where call audio goes now, and where it could go; null before Android 12. */
    fun describeRouting(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Api31.describe(audio)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private object Api31 {
        fun register(
            audio: AudioManager,
            executor: Executor,
            onModeChanged: () -> Unit,
            onCallDeviceChanged: (AudioDeviceInfo?) -> Unit,
        ): Any {
            val mode = AudioManager.OnModeChangedListener { onModeChanged() }
            val device = AudioManager.OnCommunicationDeviceChangedListener { onCallDeviceChanged(it) }
            audio.addOnModeChangedListener(executor, mode)
            audio.addOnCommunicationDeviceChangedListener(executor, device)
            return mode to device
        }

        fun unregister(audio: AudioManager, registered: Any) {
            val pair = registered as Pair<*, *>
            audio.removeOnModeChangedListener(pair.first as AudioManager.OnModeChangedListener)
            audio.removeOnCommunicationDeviceChangedListener(
                pair.second as AudioManager.OnCommunicationDeviceChangedListener
            )
        }

        fun describe(audio: AudioManager): String {
            val now = label(audio.communicationDevice)
            val options = audio.availableCommunicationDevices.joinToString("、") { label(it) }
            return "通話聲音：$now（可選：${options.ifEmpty { "無" }}）"
        }
    }

    companion object {
        fun label(device: AudioDeviceInfo?): String = when (device?.type) {
            null -> "未指定"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "擴音"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "聽筒"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "藍牙耳機"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "藍牙耳機（LE）"
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "有線耳機"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB 耳機"
            else -> "其他（類型 ${device.type}）"
        }
    }
}
