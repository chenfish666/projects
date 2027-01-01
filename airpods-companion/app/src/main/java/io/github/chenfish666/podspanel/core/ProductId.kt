package io.github.chenfish666.podspanel.core

/**
 * The product number a paired Bluetooth device states about itself (its Device ID record). For
 * Apple's headphones it is the very number their broadcasts carry as the model.
 */
object ProductId {

    private const val VENDOR_APPLE = 0x004C
    private const val SOURCE_BLUETOOTH_SIG = 1

    /** The model code as in [PodModel], or null when the record is not that of Apple headphones. */
    fun modelCode(vendorSource: Int, vendor: Int, product: Int): Int? {
        if (vendorSource != SOURCE_BLUETOOTH_SIG || vendor != VENDOR_APPLE) return null
        if (product shr 8 != 0x20) return null
        // The broadcast sends the low byte first.
        return ((product and 0xFF) shl 8) or (product shr 8)
    }
}
