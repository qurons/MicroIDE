package com.microide.feature.usb.serial

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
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
 * Framework-only USB CDC-ACM serial transport (MI-121). Uses [UsbManager] + [UsbDeviceConnection] control
 * and bulk transfers, so it works for the MVP target boards that enumerate as a Communications Device —
 * ESP32-S3 native USB and Arduino Uno R3 — without any external dependency. Vendor chipsets (CH340/CP210x/
 * FTDI/PL2303) need chip-specific init and are handled by the follow-up driver work
 * (docs/notes/MI-121-serial.md), not here.
 *
 * On-device read/write is not exercised in CI (no USB host); the surrounding pure logic is unit-tested.
 */
class CdcAcmSerialTransport(
    context: Context,
    private val deviceName: String,
) : SerialTransport {

    private val usbManager: UsbManager? = context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
    override val incoming: Flow<ByteArray> = _incoming.asSharedFlow()

    private var connection: UsbDeviceConnection? = null
    private var dataInterface: UsbInterface? = null
    private var readEndpoint: UsbEndpoint? = null
    private var writeEndpoint: UsbEndpoint? = null
    private var readJob: Job? = null
    private var _open = false

    override val isOpen: Boolean get() = _open

    override suspend fun open(settings: SerialSettings): AppResult<Unit> {
        SerialSettings.validate(settings).let { if (it is AppResult.Failure) return it }
        val manager = usbManager ?: return deviceFailure(DeviceKind.IO, "no UsbManager")
        val device = manager.deviceList[deviceName]
            ?: return deviceFailure(DeviceKind.NOT_FOUND, "device not attached")
        if (!manager.hasPermission(device)) {
            return deviceFailure(DeviceKind.PERMISSION_DENIED, deviceName)
        }

        val comm = (0 until device.interfaceCount).map(device::getInterface).firstOrNull { it.isCommunications }
        val data = (0 until device.interfaceCount).map(device::getInterface).firstOrNull { it.hasBulkPair() }
            ?: comm ?: return unsupported("serial.cdc_acm_interface")

        val conn = manager.openDevice(device)
            ?: return deviceFailure(DeviceKind.IO, "openDevice returned null")
        if (!conn.claimInterface(data, true)) {
            conn.close()
            return deviceFailure(DeviceKind.BUSY, "claimInterface failed")
        }

        readEndpoint = data.findEndpoint(UsbConstants.USB_DIR_IN)
        writeEndpoint = data.findEndpoint(UsbConstants.USB_DIR_OUT)
        if (readEndpoint == null || writeEndpoint == null) {
            conn.releaseInterface(data)
            conn.close()
            return unsupported("serial.cdc_acm_bulk_endpoints")
        }

        val lineCoding = lineCodingBytes(settings)
        val controlIndex = (comm ?: data).id
        val coded = conn.controlTransfer(REQTYPE_HOST_TO_INTERFACE, SET_LINE_CODING, 0, controlIndex, lineCoding, lineCoding.size, TIMEOUT_MS)
        val state = conn.controlTransfer(REQTYPE_HOST_TO_INTERFACE, SET_CONTROL_LINE_STATE, DTR_RTS, controlIndex, null, 0, TIMEOUT_MS)
        if (coded < 0 || state < 0) {
            conn.releaseInterface(data)
            conn.close()
            return deviceFailure(DeviceKind.IO, "line coding rejected")
        }

        connection = conn
        dataInterface = data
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

    override suspend fun close() {
        _open = false
        readJob?.cancel()
        readJob = null
        runCatching { dataInterface?.let { connection?.releaseInterface(it) } }
        runCatching { connection?.close() }
        connection = null
        dataInterface = null
        readEndpoint = null
        writeEndpoint = null
    }

    private fun startReadLoop() {
        readJob = scope.launch {
            val endpoint = readEndpoint ?: return@launch
            val buffer = ByteArray(READ_BUFFER_BYTES)
            while (isActive && _open) {
                val count = connection?.bulkTransfer(endpoint, buffer, buffer.size, READ_TIMEOUT_MS) ?: -1
                when {
                    count > 0 -> _incoming.tryEmit(buffer.copyOf(count))
                    count < 0 -> break // device error / detached
                }
            }
        }
    }

    private fun deviceFailure(kind: DeviceKind, detail: String): AppResult<Unit> =
        AppResult.failure(AppError.Device(kind, detail))

    private fun unsupported(feature: String): AppResult<Unit> =
        AppResult.failure(AppError.Unsupported(feature))

    override fun equals(other: Any?): Boolean = other is CdcAcmSerialTransport && other.deviceName == deviceName
    override fun hashCode(): Int = deviceName.hashCode()

    companion object {
        private const val REQTYPE_HOST_TO_INTERFACE = 0x21
        private const val SET_LINE_CODING = 0x20
        private const val SET_CONTROL_LINE_STATE = 0x22
        private const val DTR_RTS = 0x03
        private const val TIMEOUT_MS = 1000
        private const val READ_TIMEOUT_MS = 200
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

private const val USB_CLASS_COMMUNICATION = 0x02

private val UsbInterface.isCommunications: Boolean
    get() = interfaceClass.toInt() and 0xFF == USB_CLASS_COMMUNICATION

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
