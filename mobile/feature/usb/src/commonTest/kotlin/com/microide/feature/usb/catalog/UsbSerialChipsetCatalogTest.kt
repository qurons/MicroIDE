package com.microide.feature.usb.catalog

import com.microide.feature.usb.model.TestDevices
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UsbSerialChipsetCatalogTest {

    @Test
    fun identifiesKnownVendorIds() {
        assertEquals(ChipsetKind.CP210X, identify(0x10AC, 0xEA60).kind)
        assertEquals(ChipsetKind.WCH_CH340, identify(0x1A86, 0x7523).kind)
        assertEquals(ChipsetKind.FTDI, identify(0x0403, 0x6001).kind)
        assertEquals(ChipsetKind.PROLIFIC_PL2303, identify(0x067B, 0x2303).kind)
        assertEquals(ChipsetKind.ESPRESSIF_NATIVE_CDC, identify(0x303A, 0x1001).kind)
        assertEquals(ChipsetKind.ARDUINO_CDC, identify(0x2341, 0x0043).kind)
    }

    @Test
    fun exactMatchesAreSerialCandidates() {
        assertTrue(identify(0x1A86, 0x7523).isSerialCandidate)
        assertEquals(MatchConfidence.EXACT, identify(0x0403, 0x6015).confidence)
    }

    @Test
    fun fallsBackToCdcAcmClassForUnknownVendor() {
        val match = UsbSerialChipsetCatalog.identify(
            TestDevices.descriptor(vendor = 0x9999, product = 0x0001, interfaces = listOf(TestDevices.cdcInterface())),
        )
        assertEquals(ChipsetKind.CDC_ACM_GENERIC, match.kind)
        assertEquals(MatchConfidence.INFERRED, match.confidence)
        assertTrue(match.isSerialCandidate)
    }

    @Test
    fun unknownWithoutCdcIsNotCandidate() {
        val match = UsbSerialChipsetCatalog.identify(
            TestDevices.descriptor(vendor = 0x9999, product = 0x0001, interfaces = listOf(TestDevices.vendorInterface())),
        )
        assertEquals(ChipsetKind.UNKNOWN, match.kind)
        assertEquals(MatchConfidence.NONE, match.confidence)
        assertFalse(match.isSerialCandidate)
    }

    private fun identify(vendor: Int, product: Int) = UsbSerialChipsetCatalog.identify(vendor, product)
}
