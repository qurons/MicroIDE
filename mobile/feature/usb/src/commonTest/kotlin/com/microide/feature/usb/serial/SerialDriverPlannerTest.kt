package com.microide.feature.usb.serial

import com.microide.feature.usb.catalog.UsbSerialChipsetCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SerialDriverPlannerTest {

    private fun plan(vendor: Int, product: Int, cdc: Boolean = false) =
        SerialDriverPlanner.plan(UsbSerialChipsetCatalog.identify(vendor, product, cdc))

    @Test
    fun cdcDevicesAreConnectableViaFramework() {
        assertTrue(plan(0x303A, 0x1001).isConnectableNow) // ESP32-S3 native
        assertTrue(plan(0x2341, 0x0043).isConnectableNow) // Uno R3
        val generic = plan(0x9999, 0x0001, cdc = true)
        assertEquals(SerialDriverSupport.FRAMEWORK_CDC_ACM, generic.support)
        assertTrue(generic.isConnectableNow)
    }

    @Test
    fun vendorChipsetsNeedDriverFollowUp() {
        for (vid in listOf(0x10AC, 0x1A86, 0x0403, 0x067B)) {
            val result = plan(vid, 0x0001)
            assertEquals(SerialDriverSupport.VENDOR_DRIVER_REQUIRED, result.support, "vid=$vid")
            assertFalse(result.isConnectableNow)
        }
    }

    @Test
    fun unknownIsUnsupported() {
        assertEquals(SerialDriverSupport.UNSUPPORTED, plan(0x9999, 0x0001).support)
    }
}
