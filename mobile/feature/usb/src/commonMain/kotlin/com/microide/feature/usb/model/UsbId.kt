package com.microide.feature.usb.model

/**
 * A USB vendor/product identifier pair (MI-120). Values are the raw 16-bit numbers reported by the
 * USB Host API; [format] renders the conventional lowercase `vvvv:pppp` form used in datasheets.
 */
data class UsbId(val vendorId: Int, val productId: Int) {
    init {
        require(vendorId in MIN..MAX) { "vendorId out of range: $vendorId" }
        require(productId in MIN..MAX) { "productId out of range: $productId" }
    }

    fun format(): String = "${hex(vendorId)}:${hex(productId)}"

    override fun toString(): String = format()

    companion object {
        private const val MIN = 0
        private const val MAX = 0xFFFF

        private fun hex(value: Int): String = value.toString(16).padStart(4, '0')
    }
}
