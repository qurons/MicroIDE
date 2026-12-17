package com.microide.feature.usb.serial

import android.content.Context
import android.hardware.usb.UsbManager
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * USB serial transport backed by usb-serial-for-android (MIT), covering the bridges found on clone boards —
 * CH340/CH341, CP210x, FTDI, PL2303 — plus CDC-ACM (Uno R3 16U2, ESP32-S3/C3 native USB). Implements
 * [SerialLineControl] so uploaders can drive DTR/RTS (auto-reset, ESP boot strapping) and switch baud rates.
 *
 * Replaces [CdcAcmSerialTransport] as the default factory, which only spoke CDC-ACM, so CH340 Uno/Nano/Mega
 * clones and CP2102 ESP32/NodeMCU boards could not be opened at all.
 */
class UsbSerialPortTransport(
    context: Context,
    private val deviceName: String,
) : SerialTransport, SerialLineControl {

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
    override val incoming: Flow<ByteArray> = _incoming.asSharedFlow()

    private var port: UsbSerialPort? = null
    private var settings: SerialSettings = SerialSettings.DEFAULT
    private var readJob: Job? = null

    override val isOpen: Boolean get() = port?.isOpen == true

    override suspend fun open(settings: SerialSettings): AppResult<Unit> = withContext(Dispatchers.IO) {
        SerialSettings.validate(settings).let { if (it is AppResult.Failure) return@withContext it }
        val manager = usbManager ?: return@withContext failure(DeviceKind.IO, "no UsbManager")
        val device = manager.deviceList[deviceName] ?: return@withContext failure(DeviceKind.NOT_FOUND, "device not attached")
        if (!manager.hasPermission(device)) return@withContext failure(DeviceKind.PERMISSION_DENIED, deviceName)

        val driver = UsbSerialProber.getDefaultProber().probeDevice(device)
            ?: runCatching { CdcAcmSerialDriver(device) }.getOrNull()
            ?: return@withContext AppResult.failure(AppError.Unsupported("serial.driver_${device.vendorId}_${device.productId}"))
        val connection = manager.openDevice(device) ?: return@withContext failure(DeviceKind.IO, "openDevice returned null")
        val candidate = driver.ports.firstOrNull() ?: run {
            connection.close()
            return@withContext AppResult.failure(AppError.Unsupported("serial.no_port"))
        }
        try {
            candidate.open(connection)
            candidate.setParameters(settings.baudRate, settings.dataBits, settings.stopBits.toDriver(), settings.parity.toDriver())
            runCatching { candidate.dtr = true }
            runCatching { candidate.rts = true }
        } catch (e: IOException) {
            runCatching { candidate.close() }
            return@withContext failure(DeviceKind.IO, e.message ?: "open failed")
        }
        port = candidate
        this@UsbSerialPortTransport.settings = settings
        startReadLoop(candidate)
        AppResult.success(Unit)
    }

    override suspend fun write(bytes: ByteArray): AppResult<Unit> = withContext(Dispatchers.IO) {
        val p = port ?: return@withContext failure(DeviceKind.NOT_FOUND, "not open")
        try {
            p.write(bytes, WRITE_TIMEOUT_MS)
            AppResult.success(Unit)
        } catch (e: IOException) {
            failure(DeviceKind.IO, e.message ?: "write failed")
        }
    }

    override suspend fun close() {
        readJob?.cancel()
        readJob = null
        withContext(Dispatchers.IO) { runCatching { port?.close() } }
        port = null
    }

    override suspend fun setDtr(value: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching { port?.dtr = value }.isSuccess && port != null
    }

    override suspend fun setRts(value: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching { port?.rts = value }.isSuccess && port != null
    }

    override suspend fun setBaudRate(baudRate: Int): Boolean = withContext(Dispatchers.IO) {
        val p = port ?: return@withContext false
        runCatching {
            p.setParameters(baudRate, settings.dataBits, settings.stopBits.toDriver(), settings.parity.toDriver())
            settings = settings.copy(baudRate = baudRate)
        }.isSuccess
    }

    private fun startReadLoop(p: UsbSerialPort) {
        readJob = scope.launch {
            val buffer = ByteArray(READ_BUFFER_BYTES)
            while (isActive && p.isOpen) {
                val count = try {
                    p.read(buffer, READ_TIMEOUT_MS)
                } catch (e: IOException) {
                    -1
                }
                when {
                    count > 0 -> _incoming.tryEmit(buffer.copyOf(count))
                    count < 0 -> break
                }
            }
        }
    }

    private fun failure(kind: DeviceKind, detail: String): AppResult<Unit> = AppResult.failure(AppError.Device(kind, detail))

    private fun StopBits.toDriver() = if (this == StopBits.TWO) UsbSerialPort.STOPBITS_2 else UsbSerialPort.STOPBITS_1
    private fun Parity.toDriver() = when (this) {
        Parity.NONE -> UsbSerialPort.PARITY_NONE
        Parity.ODD -> UsbSerialPort.PARITY_ODD
        Parity.EVEN -> UsbSerialPort.PARITY_EVEN
    }

    override fun equals(other: Any?): Boolean = other is UsbSerialPortTransport && other.deviceName == deviceName
    override fun hashCode(): Int = deviceName.hashCode()

    private companion object {
        const val WRITE_TIMEOUT_MS = 2000
        const val READ_TIMEOUT_MS = 100
        const val READ_BUFFER_BYTES = 4096
    }
}
