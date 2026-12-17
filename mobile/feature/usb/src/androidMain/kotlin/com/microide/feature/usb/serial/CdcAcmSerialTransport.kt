package com.microide.feature.usb.serial

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.util.Log
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Multi-chipset Android USB Host serial transport (MI-121 / Task 4).
 *
 * Supports without external dependencies:
 * - **CDC-ACM & WCH CH343/CH9102 ("USB Single Serial") & Espressif Native USB (`0x303A`) & Arduino (`0x2341`/`0x2A03`)**
 * - **Silicon Labs CP210x** (`0x10C4:EA60/EA70` — ESP32 DevKitC-1 COM port)
 * - **Legacy WCH CH340 / CH341** (`0x1A86:7523/5523` vendor-class `0xFF`)
 * - **FTDI FT232R / FT232H** (`0x0403:6001/6014/6015`)
 */
class CdcAcmSerialTransport(
    context: Context,
    private val deviceName: String,
) : SerialTransport {

    private enum class DriverMode { CDC_ACM, CP210X, CH340, FTDI }

    private val usbManager: UsbManager? = context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
    override val incoming: Flow<ByteArray> = _incoming.asSharedFlow()

    private var connection: UsbDeviceConnection? = null
    private var dataInterface: UsbInterface? = null
    private var commInterface: UsbInterface? = null
    private var readEndpoint: UsbEndpoint? = null
    private var writeEndpoint: UsbEndpoint? = null
    private var activeMode: DriverMode = DriverMode.CDC_ACM
    private var activeControlIndex: Int = 0
    private var readJob: Job? = null
    @Volatile
    private var _open = false

    override val isOpen: Boolean get() = _open

    override suspend fun open(settings: SerialSettings): AppResult<Unit> {
        SerialSettings.validate(settings).let { if (it is AppResult.Failure) return it }
        if (_open) close()
        val manager = usbManager ?: return deviceFailure(DeviceKind.IO, "no UsbManager")

        Log.d(TAG, "USB deviceList=${manager.deviceList.keys}, requested='$deviceName'")
        val device = manager.deviceList[deviceName]
            ?: UsbDeviceMatcher.findFlashableDevice(manager)
            ?: return deviceFailure(DeviceKind.NOT_FOUND, "No compatible USB serial board attached")

        val vid = device.vendorId
        val pid = device.productId
        val vidPid = "${vid.toString(16).padStart(4, '0').uppercase()}:${pid.toString(16).padStart(4, '0').uppercase()}"
        val interfaces = (0 until device.interfaceCount).map(device::getInterface)
        val comm = interfaces.firstOrNull { it.isCommunications }
        val data = interfaces.firstOrNull { it.hasBulkPair() }
            ?: return unsupported("serial.no_bulk_endpoints_$vidPid")

        Log.d(
            TAG,
            "Resolved device=${device.deviceName} product='${device.productName}' VID:PID=$vidPid " +
                "hasPermission=${manager.hasPermission(device)} ifaces=${device.interfaceCount} comm=${comm?.id} data=${data.id}",
        )

        if (!manager.hasPermission(device)) {
            return deviceFailure(DeviceKind.PERMISSION_DENIED, "USB permission required for $vidPid")
        }

        val conn = manager.openDevice(device)
            ?: return deviceFailure(DeviceKind.IO, "openDevice returned null for $vidPid")

        if (comm != null && comm !== data) {
            conn.claimInterface(comm, true)
        }
        if (!conn.claimInterface(data, true)) {
            if (comm != null && comm !== data) conn.releaseInterface(comm)
            conn.close()
            return deviceFailure(DeviceKind.BUSY, "claimInterface failed for $vidPid")
        }

        readEndpoint = data.findEndpoint(UsbConstants.USB_DIR_IN)
        writeEndpoint = data.findEndpoint(UsbConstants.USB_DIR_OUT)
        if (readEndpoint == null || writeEndpoint == null) {
            conn.releaseInterface(data)
            if (comm != null && comm !== data) conn.releaseInterface(comm)
            conn.close()
            return unsupported("serial.missing_bulk_endpoints_$vidPid")
        }

        // Critical: WCH CH343 (1A86:55D3 "USB Single Serial") & CH9102 (1A86:55D4) expose a standard
        // USB CDC-ACM communications interface (class 0x02) and reject legacy CH340 vendor transfers!
        val controlIdx = (comm ?: data).id
        val (mode, initOk) = when {
            vid == VENDOR_SILICON_LABS -> DriverMode.CP210X to initCp210x(conn, data.id, settings)
            vid == VENDOR_FTDI -> DriverMode.FTDI to initFtdi(conn, data.id, settings)
            vid == VENDOR_WCH && comm != null -> {
                if (initCdcAcm(conn, controlIdx, settings, tolerant = false)) {
                    DriverMode.CDC_ACM to true
                } else {
                    DriverMode.CH340 to initCh340(conn, settings)
                }
            }
            vid == VENDOR_WCH -> DriverMode.CH340 to initCh340(conn, settings)
            else -> DriverMode.CDC_ACM to initCdcAcm(conn, controlIdx, settings, tolerant = (vid == VENDOR_ESPRESSIF))
        }
        Log.d(TAG, "Chipset init vid=$vidPid mode=$mode baud=${settings.baudRate} ok=$initOk")
        if (!initOk) {
            conn.releaseInterface(data)
            if (comm != null && comm !== data) conn.releaseInterface(comm)
            conn.close()
            return deviceFailure(DeviceKind.IO, "serial init failed ($mode) for $vidPid")
        }

        connection = conn
        dataInterface = data
        commInterface = comm
        activeMode = mode
        activeControlIndex = if (mode == DriverMode.CDC_ACM) controlIdx else data.id
        _open = true
        startReadLoop()
        return AppResult.success(Unit)
    }

    override suspend fun write(bytes: ByteArray): AppResult<Unit> {
        val endpoint = writeEndpoint ?: return deviceFailure(DeviceKind.NOT_FOUND, "not open")
        if (!_open) return deviceFailure(DeviceKind.NOT_FOUND, "not open")
        val sent = connection?.bulkTransfer(endpoint, bytes, bytes.size, TIMEOUT_MS) ?: -1
        return if (sent == bytes.size) {
            AppResult.success(Unit)
        } else {
            deviceFailure(DeviceKind.IO, "bulk write returned $sent of ${bytes.size}")
        }
    }

    override suspend fun setControlLines(dtr: Boolean, rts: Boolean): AppResult<Unit> {
        val conn = connection ?: return deviceFailure(DeviceKind.NOT_FOUND, "not open")
        if (!_open) return deviceFailure(DeviceKind.NOT_FOUND, "not open")
        val dtrBit = if (dtr) 1 else 0
        val rtsBit = if (rts) 2 else 0
        val rc = when (activeMode) {
            DriverMode.CDC_ACM ->
                conn.controlTransfer(REQTYPE_HOST_TO_INTERFACE, SET_CONTROL_LINE_STATE, dtrBit or rtsBit, activeControlIndex, null, 0, TIMEOUT_MS)
            DriverMode.CP210X ->
                conn.controlTransfer(0x41, 0x07, 0x0300 or dtrBit or rtsBit, activeControlIndex, null, 0, TIMEOUT_MS)
            DriverMode.CH340 -> {
                // CH340 modem control bits are active-low: bit 5 = DTR, bit 6 = RTS
                val activeBits = (if (dtr) 0x20 else 0) or (if (rts) 0x40 else 0)
                conn.controlTransfer(0x40, 0xA4, activeBits.inv() and 0xFF, 0, null, 0, TIMEOUT_MS)
            }
            DriverMode.FTDI ->
                conn.controlTransfer(0x40, 0x01, 0x0300 or dtrBit or rtsBit, activeControlIndex + 1, null, 0, TIMEOUT_MS)
        }
        Log.d(TAG, "setControlLines(mode=$activeMode, dtr=$dtr, rts=$rts) -> rc=$rc")
        return if (rc >= 0) AppResult.success(Unit) else deviceFailure(DeviceKind.IO, "setControlLines failed ($rc)")
    }

    override suspend fun close() {
        _open = false
        readJob?.cancel()
        readJob = null
        runCatching { dataInterface?.let { connection?.releaseInterface(it) } }
        runCatching {
            val comm = commInterface
            if (comm != null && comm !== dataInterface) connection?.releaseInterface(comm)
        }
        runCatching { connection?.close() }
        connection = null
        dataInterface = null
        commInterface = null
        readEndpoint = null
        writeEndpoint = null
    }

    private fun startReadLoop() {
        readJob = scope.launch {
            val endpoint = readEndpoint ?: return@launch
            val buffer = ByteArray(READ_BUFFER_BYTES)
            while (isActive && _open) {
                val conn = connection ?: break
                // Note: On Android UsbDeviceConnection.bulkTransfer, normal idle read timeout returns -1.
                // Do NOT break on -1; keep polling while _open is true!
                val count = conn.bulkTransfer(endpoint, buffer, buffer.size, READ_TIMEOUT_MS)
                if (count > 0) {
                    _incoming.tryEmit(buffer.copyOf(count))
                }
            }
        }
    }

    /** Standard USB CDC-ACM (WCH CH343/CH9102, Arduino Uno R3/Leonardo/Micro, ESP32-S3 Native USB). */
    private fun initCdcAcm(conn: UsbDeviceConnection, controlIndex: Int, settings: SerialSettings, tolerant: Boolean): Boolean {
        val lineCoding = lineCodingBytes(settings)
        val coded = conn.controlTransfer(REQTYPE_HOST_TO_INTERFACE, SET_LINE_CODING, 0, controlIndex, lineCoding, lineCoding.size, TIMEOUT_MS)
        // Start with DTR=false, RTS=false so opening Serial Monitor does not accidentally hold ESP32 in reset/bootloader!
        val state = conn.controlTransfer(REQTYPE_HOST_TO_INTERFACE, SET_CONTROL_LINE_STATE, 0x00, controlIndex, null, 0, TIMEOUT_MS)
        Log.d(TAG, "initCdcAcm(index=$controlIndex, baud=${settings.baudRate}) coded=$coded state=$state")
        return tolerant || (coded >= 0 && state >= 0)
    }

    /** Silicon Labs CP2102/CP2104/CP210x UART bridge (VID 0x10C4). */
    private fun initCp210x(conn: UsbDeviceConnection, ifaceId: Int, settings: SerialSettings): Boolean {
        if (conn.controlTransfer(0x41, 0x00, 0x0001, ifaceId, null, 0, TIMEOUT_MS) < 0) return false
        val baud = settings.baudRate
        val baudBytes = byteArrayOf(
            (baud and 0xFF).toByte(),
            ((baud shr 8) and 0xFF).toByte(),
            ((baud shr 16) and 0xFF).toByte(),
            ((baud shr 24) and 0xFF).toByte(),
        )
        if (conn.controlTransfer(0x41, 0x1E, 0, ifaceId, baudBytes, baudBytes.size, TIMEOUT_MS) < 0) return false
        val lineCtl = (settings.dataBits shl 8) or (settings.parity.code shl 4) or settings.stopBits.code
        conn.controlTransfer(0x41, 0x03, lineCtl, ifaceId, null, 0, TIMEOUT_MS)
        // DTR=false, RTS=false (mask 0x0300, value 0x0000) so board keeps running normally
        conn.controlTransfer(0x41, 0x07, 0x0300, ifaceId, null, 0, TIMEOUT_MS)
        return true
    }

    /** Legacy WCH CH340 / CH341 vendor-class USB-UART bridge (VID 0x1A86, PID 0x7523/0x5523). */
    private fun initCh340(conn: UsbDeviceConnection, settings: SerialSettings): Boolean {
        if (conn.controlTransfer(0x40, 0xA1, 0, 0, null, 0, TIMEOUT_MS) < 0) return false
        conn.controlTransfer(0x40, 0x9A, 0x2518, 0x00C3, null, 0, TIMEOUT_MS)
        val (factor, divisor) = ch340BaudFactors(settings.baudRate)
        if (conn.controlTransfer(0x40, 0x9A, 0x1312, factor, null, 0, TIMEOUT_MS) < 0) return false
        conn.controlTransfer(0x40, 0x9A, 0x0F2C, divisor, null, 0, TIMEOUT_MS)
        // DTR/RTS inactive (active-low bits 5 & 6 high)
        conn.controlTransfer(0x40, 0xA4, 0xFF, 0, null, 0, TIMEOUT_MS)
        return true
    }

    /** FTDI FT232R / FT232H UART bridge (VID 0x0403). */
    private fun initFtdi(conn: UsbDeviceConnection, ifaceId: Int, settings: SerialSettings): Boolean {
        val index = ifaceId + 1
        if (conn.controlTransfer(0x40, 0x00, 0x0000, index, null, 0, TIMEOUT_MS) < 0) return false
        val divisor = (3_000_000 / settings.baudRate.coerceAtLeast(300)).coerceAtLeast(1)
        if (conn.controlTransfer(0x40, 0x03, divisor and 0xFFFF, index, null, 0, TIMEOUT_MS) < 0) return false
        conn.controlTransfer(0x40, 0x04, settings.dataBits and 0xFF, index, null, 0, TIMEOUT_MS)
        conn.controlTransfer(0x40, 0x01, 0x0300, index, null, 0, TIMEOUT_MS)
        return true
    }

    private fun ch340BaudFactors(baudRate: Int): Pair<Int, Int> = when (baudRate) {
        9600 -> 0xB282 to 0x0008
        19200 -> 0xD982 to 0x0007
        38400 -> 0x6483 to 0x0007
        57600 -> 0x9883 to 0x0007
        115200 -> 0xCC83 to 0x0007
        230400 -> 0xE683 to 0x0007
        460800 -> 0xF383 to 0x0007
        921600 -> 0xF387 to 0x0007
        else -> 0xCC83 to 0x0007
    }

    private fun deviceFailure(kind: DeviceKind, detail: String): AppResult<Unit> =
        AppResult.failure(AppError.Device(kind, detail))

    private fun unsupported(feature: String): AppResult<Unit> =
        AppResult.failure(AppError.Unsupported(feature))

    override fun equals(other: Any?): Boolean = other is CdcAcmSerialTransport && other.deviceName == deviceName
    override fun hashCode(): Int = deviceName.hashCode()

    companion object {
        private const val TAG = "MICROIDE_FLASH"
        private const val VENDOR_SILICON_LABS = 0x10C4
        private const val VENDOR_WCH = 0x1A86
        private const val VENDOR_FTDI = 0x0403
        private const val VENDOR_ESPRESSIF = 0x303A

        private const val REQTYPE_HOST_TO_INTERFACE = 0x21
        private const val SET_LINE_CODING = 0x20
        private const val SET_CONTROL_LINE_STATE = 0x22
        private const val TIMEOUT_MS = 1000
        private const val READ_TIMEOUT_MS = 150
        private const val READ_BUFFER_BYTES = 4096

        private fun lineCodingBytes(settings: SerialSettings): ByteArray {
            val baud = settings.baudRate
            return byteArrayOf(
                (baud and 0xFF).toByte(),
                ((baud shr 8) and 0xFF).toByte(),
                ((baud shr 16) and 0xFF).toByte(),
                ((baud shr 24) and 0xFF).toByte(),
                settings.stopBits.code.toByte(),
                settings.parity.code.toByte(),
                settings.dataBits.toByte(),
            )
        }
    }
}

/** VID:PID whitelist matching all supported Espressif Native USB, UART bridges, and Arduino boards. */
object UsbDeviceMatcher {
    private val KNOWN_VENDORS = setOf(
        0x303A, // Espressif Native USB (ESP32-S3/S2/C3/C6)
        0x10C4, // Silicon Labs CP210x (CP2102/CP2104)
        0x1A86, // WCH CH340/CH341/CH343/CH9102
        0x0403, // FTDI FT232R/FT232H
        0x2341, // Arduino LLC
        0x2A03, // Arduino.org
        0x067B, // Prolific PL2303
    )

    fun isFlashable(device: UsbDevice): Boolean {
        if (device.vendorId in KNOWN_VENDORS) return true
        return (0 until device.interfaceCount).any { idx ->
            val iface = device.getInterface(idx)
            iface.isCommunications || iface.hasBulkPair()
        }
    }

    fun findFlashableDevice(usbManager: UsbManager): UsbDevice? =
        usbManager.deviceList.values.firstOrNull { isFlashable(it) }
}

private const val USB_CLASS_COMMUNICATION = 0x02

private val UsbInterface.isCommunications: Boolean
    get() = interfaceClass and 0xFF == USB_CLASS_COMMUNICATION

private fun UsbInterface.hasBulkPair(): Boolean =
    findEndpoint(UsbConstants.USB_DIR_IN) != null &&
        findEndpoint(UsbConstants.USB_DIR_OUT) != null

private fun UsbInterface.findEndpoint(direction: Int): UsbEndpoint? {
    for (i in 0 until endpointCount) {
        val endpoint = getEndpoint(i) ?: continue
        if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK && endpoint.direction == direction) return endpoint
    }
    return null
}
