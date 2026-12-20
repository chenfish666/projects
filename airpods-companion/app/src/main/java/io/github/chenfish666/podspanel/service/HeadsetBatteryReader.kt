package io.github.chenfish666.podspanel.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAssignedNumbers
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.chenfish666.podspanel.core.HeadsetBattery
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Reads the battery level of Bluetooth headphones that are not AirPods, such as the
 * Audio-Technica ATH-SR30BT: the same level the system shows in its Bluetooth settings.
 *
 * The headphones report it over the hands-free link. Three ways lead to it, all tried, because
 * which of them a phone lets an app use differs between systems:
 *
 * - [Source.VENDOR_EVENT]: the headphones' own report, passed on by the Bluetooth system with a
 *   public broadcast. Comes at connection and at every change.
 * - [Source.SYSTEM_EVENT]: the system's own notice that a device's level changed. Not part of the
 *   public API, but sent to every app holding the Bluetooth permission.
 * - [Source.QUERY]: asking the system for the level it last heard, through a method the platform
 *   hides. The only one that also works when the service starts after the report was sent.
 *
 * Callbacks arrive on the main thread.
 */
@SuppressLint("MissingPermission")
class HeadsetBatteryReader(
    private val context: Context,
    private val onLevel: (address: String?, level: Int, source: Source) -> Unit,
) {

    enum class Source(val label: String) {
        VENDOR_EVENT("耳機回報"),
        SYSTEM_EVENT("系統電量通知"),
        QUERY("向系統查詢"),
    }

    /** What the last query answered, for the diagnostics. */
    var lastQuery: String = "尚未查詢"
        private set

    /** How many reports arrived by each way, for the diagnostics. */
    val received = Source.entries.associateWith { 0 }.toMutableMap()

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val address = deviceOf(intent)?.address
            when (intent.action) {
                ACTION_BATTERY_LEVEL_CHANGED ->
                    HeadsetBattery.fromSystem(intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1))
                        ?.let { deliver(address, it, Source.SYSTEM_EVENT) }
                BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT -> {
                    val command = intent.getStringExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD)
                    @Suppress("DEPRECATION")
                    val args = (intent.extras?.get(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_ARGS) as? Array<*>)
                        ?.toList() ?: return
                    HeadsetBattery.fromVendorEvent(command, args)?.let { deliver(address, it, Source.VENDOR_EVENT) }
                }
            }
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
            addAction(BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT)
            // The vendor broadcast only reaches receivers that name the vendor.
            addCategory(COMPANY_CATEGORY + "." + BluetoothAssignedNumbers.APPLE)
            addCategory(COMPANY_CATEGORY + "." + BluetoothAssignedNumbers.PLANTRONICS)
        }
        // Both come from the Bluetooth system's own process, which is not the core system, so
        // a receiver closed to other apps would not hear them. Both are protected broadcasts
        // that no app can send.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        registered = true
    }

    fun stop() {
        if (!registered) return
        context.unregisterReceiver(receiver)
        registered = false
    }

    /** Asks the system for the device's last known level; null when unknown or not allowed. */
    fun query(device: BluetoothDevice): Int? {
        val raw = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                HiddenApiBypass.invoke(BluetoothDevice::class.java, device, "getBatteryLevel") as? Int
            } else {
                null
            }
        } catch (e: Exception) {
            val cause = (e.cause ?: e)
            lastQuery = "無法查詢（${cause.javaClass.simpleName}）"
            // One line: while no level is known this is retried every few seconds.
            Log.w(TAG, "Could not ask for the battery level: $cause")
            return null
        }
        val level = raw?.let(HeadsetBattery::fromSystem)
        lastQuery = when {
            level != null -> "$level%"
            raw == null -> "沒有回應"
            else -> "系統還不知道（$raw）"
        }
        if (level != null) received[Source.QUERY] = received.getValue(Source.QUERY) + 1
        return level
    }

    private fun deliver(address: String?, level: Int, source: Source) {
        received[source] = received.getValue(source) + 1
        onLevel(address, level, source)
    }

    private fun deviceOf(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private companion object {
        const val TAG = "HeadsetBattery"

        // Hidden in the SDK; the values are fixed in the platform.
        const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"

        const val COMPANY_CATEGORY = BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY
    }
}
