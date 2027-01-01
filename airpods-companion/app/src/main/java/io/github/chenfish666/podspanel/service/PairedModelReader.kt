package io.github.chenfish666.podspanel.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.ParcelUuid
import android.os.Parcelable
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.chenfish666.podspanel.core.ProductId
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Asks the paired AirPods which model they are, over the connection they have with this phone.
 *
 * Unlike a broadcast, the answer can only come from the user's own pair. Android looks the record
 * up for any app with the Bluetooth permission, but through a method it hides, so on some phones
 * this fails; the model is then learnt from the broadcasts or chosen by the user.
 *
 * Callbacks arrive on the main thread.
 */
@SuppressLint("MissingPermission")
class PairedModelReader(
    private val context: Context,
    private val onModel: (address: String, modelCode: Int) -> Unit,
) {

    /** What came of the last query, for the diagnostics. */
    var lastResult: String = "尚未查詢"
        private set

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            try {
                read(intent)
            } catch (e: Exception) {
                // The record is a class the platform hides; a phone may have changed it.
                lastResult = "無法解讀（${e.javaClass.simpleName}）"
                Log.w(TAG, "Could not read the device record", e)
            }
        }
    }

    fun start() {
        if (registered) return
        // Sent by the Bluetooth system's process under a name that only the system may use.
        ContextCompat.registerReceiver(context, receiver, IntentFilter(ACTION_SDP_RECORD), ContextCompat.RECEIVER_EXPORTED)
        registered = true
    }

    fun stop() {
        if (!registered) return
        context.unregisterReceiver(receiver)
        registered = false
    }

    fun query(device: BluetoothDevice) {
        lastResult = try {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/bluetooth/")
            val started = HiddenApiBypass.invoke(BluetoothDevice::class.java, device, "sdpSearch", DEVICE_ID)
            if (started == true) "查詢中" else "系統不接受查詢"
        } catch (e: Throwable) {
            // Throwable, as a platform that rejects the exemption fails with an Error.
            val cause = e.cause ?: e
            Log.w(TAG, "Could not ask for the device record: $cause")
            "無法查詢（${cause.javaClass.simpleName}）"
        }
    }

    @Suppress("DEPRECATION")
    private fun read(intent: Intent) {
        // Other apps' and the system's own searches are announced the same way.
        if (intent.getParcelableExtra<Parcelable>(BluetoothDevice.EXTRA_UUID) != DEVICE_ID) return
        val address = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?.address ?: return
        val record = intent.getParcelableExtra<Parcelable>(EXTRA_SDP_RECORD)
        if (record == null) {
            lastResult = "耳機沒有回答（${intent.getIntExtra(EXTRA_SDP_STATUS, -1)}）"
            return
        }
        fun number(getter: String) = HiddenApiBypass.invoke(record.javaClass, record, getter) as Int
        val source = number("getVendorIdSource")
        val vendor = number("getVendorId")
        val product = number("getProductId")
        lastResult = "廠商 %04X・產品 %04X".format(vendor, product)
        ProductId.modelCode(source, vendor, product)?.let { onModel(address, it) }
    }

    private companion object {
        const val TAG = "PairedModel"

        /** The Device ID service every Bluetooth device uses to state vendor and product. */
        val DEVICE_ID: ParcelUuid = ParcelUuid.fromString("00001200-0000-1000-8000-00805F9B34FB")

        // Hidden in the SDK; the values are fixed in the platform.
        const val ACTION_SDP_RECORD = "android.bluetooth.device.action.SDP_RECORD"
        const val EXTRA_SDP_RECORD = "android.bluetooth.device.extra.SDP_RECORD"
        const val EXTRA_SDP_STATUS = "android.bluetooth.device.extra.SDP_SEARCH_STATUS"
    }
}
