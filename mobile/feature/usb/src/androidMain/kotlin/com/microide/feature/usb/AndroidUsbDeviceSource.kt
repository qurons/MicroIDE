package com.microide.feature.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import com.microide.feature.usb.model.UsbDeviceDescriptor
import com.microide.feature.usb.model.UsbEvent
import com.microide.feature.usb.model.UsbId
import com.microide.feature.usb.model.UsbInterfaceInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android USB Host implementation of [UsbDeviceSource] (MI-120). Enumeration and lifecycle come from
 * [UsbManager] plus the ATTACHED / DETACHED / permission broadcasts; the class does not open the device or
 * claim any interface (that is MI-121). Receivers are registered in [start] and released in [stop] so the
 * Compose lifecycle in [rememberUsbDeviceSource] controls them.
 */
class AndroidUsbDeviceSource(private val context: Context) : UsbDeviceSource {

    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _devices = MutableStateFlow<List<UsbDeviceDescriptor>>(emptyList())
    override val devices: Flow<List<UsbDeviceDescriptor>> = _devices.asStateFlow()

    private val _events = MutableSharedFlow<UsbEvent>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    override val events: Flow<UsbEvent> = _events.asSharedFlow()

    override val isHostSupported: Boolean =
        usbManager != null && context.packageManager.hasSystemFeature(FEATURE_USB_HOST)

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    intent.usbDevice()?.let { publish(UsbEvent.Attached(it.deviceName)) }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    intent.usbDevice()?.let { publish(UsbEvent.Detached(it.deviceName)) }
                }
                ACTION_USB_PERMISSION -> {
                    val device = intent.usbDevice()
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (device != null) publish(UsbEvent.PermissionResult(device.deviceName, granted))
                }
            }
            refresh()
        }
    }

    fun start() {
        if (registered || usbManager == null) return
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        registered = true
        refresh()
    }

    fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    override fun requestPermission(device: UsbDeviceDescriptor) {
        val manager = usbManager ?: return
        if (device.hasPermission) return
        val target = manager.deviceList[device.name] ?: return
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        // Android 12+ (API 31+) requires FLAG_MUTABLE so UsbManager can attach EXTRA_DEVICE & EXTRA_PERMISSION_GRANTED.
        // Setting an explicit package on the Intent satisfies Android 14+ (API 34+) mutable PendingIntent security rules.
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        Log.d("MICROIDE_FLASH", "Requesting USB permission for ${device.name} (${device.id.format()})")
        val pending = PendingIntent.getBroadcast(context, device.name.hashCode(), intent, flags)
        runCatching { manager.requestPermission(target, pending) }
    }

    fun refresh() {
        val manager = usbManager ?: return
        val list = manager.deviceList.values
            .map { device -> device.toDescriptor(manager.hasPermission(device)) }
            .sortedBy { it.name }
        _devices.value = list
        Log.d("MICROIDE_FLASH", "USB refresh: ${list.size} device(s) -> ${list.joinToString { "${it.name}[${it.id.format()},perm=${it.hasPermission}]" }}")
    }

    private fun publish(event: UsbEvent) {
        _events.tryEmit(event)
        refresh()
    }

    private fun Intent.usbDevice(): UsbDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }

    companion object {
        private const val FEATURE_USB_HOST = "android.hardware.usb.host"
        private const val ACTION_USB_PERMISSION = "com.microide.feature.usb.USB_PERMISSION"
    }
}

private fun UsbDevice.toDescriptor(hasPermission: Boolean): UsbDeviceDescriptor {
    val interfaces = (0 until interfaceCount).map { index ->
        val usbInterface = getInterface(index)
        UsbInterfaceInfo(
            id = usbInterface.id,
            classCode = usbInterface.interfaceClass.toInt() and 0xFF,
            subclassCode = usbInterface.interfaceSubclass.toInt() and 0xFF,
            protocolCode = usbInterface.interfaceProtocol.toInt() and 0xFF,
            endpointCount = usbInterface.endpointCount,
        )
    }
    // getManufacturerName / getProductName / getSerialNumber require API 31; below that only VID/PID and
    // interface descriptors are available, which is enough for discovery classification.
    val namesAvailable = hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return UsbDeviceDescriptor(
        name = deviceName,
        id = UsbId(vendorId, productId),
        vendorName = if (namesAvailable) manufacturerName else null,
        productName = if (namesAvailable) productName else null,
        serialNumber = if (namesAvailable) serialNumber else null,
        deviceClass = deviceClass.toInt() and 0xFF,
        deviceSubclass = deviceSubclass.toInt() and 0xFF,
        deviceProtocol = deviceProtocol.toInt() and 0xFF,
        interfaces = interfaces,
        hasPermission = hasPermission,
    )
}
