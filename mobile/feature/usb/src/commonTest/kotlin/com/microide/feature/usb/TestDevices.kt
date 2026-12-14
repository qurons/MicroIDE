package com.microide.feature.usb.model

import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbId
import com.microide.feature.usb.model.UsbInterfaceInfo

/** Shared fixtures for the USB discovery unit tests (MI-120). */
object TestDevices {

    fun cdcInterface(id: Int = 0): UsbInterfaceInfo = UsbInterfaceInfo(
        id = id,
        classCode = UsbInterfaceInfo.CLASS_COMMUNICATION,
        subclassCode = UsbInterfaceInfo.SUBCLASS_ACM,
        protocolCode = UsbInterfaceInfo.PROTOCOL_AT_COMMANDS,
        endpointCount = 1,
    )

    fun vendorInterface(id: Int = 0): UsbInterfaceInfo = UsbInterfaceInfo(
        id = id,
        classCode = UsbInterfaceInfo.CLASS_VENDOR_SPECIFIC,
        subclassCode = 0,
        protocolCode = 0,
        endpointCount = 2,
    )

    fun descriptor(
        name: String = "usb/1",
        vendor: Int,
        product: Int,
        hasPermission: Boolean = true,
        interfaces: List<UsbInterfaceInfo> = emptyList(),
        productName: String? = null,
    ): UsbDeviceDescriptor = UsbDeviceDescriptor(
        name = name,
        id = UsbId(vendor, product),
        vendorName = null,
        productName = productName,
        serialNumber = null,
        deviceClass = 0,
        deviceSubclass = 0,
        deviceProtocol = 0,
        interfaces = interfaces,
        hasPermission = hasPermission,
    )
}
