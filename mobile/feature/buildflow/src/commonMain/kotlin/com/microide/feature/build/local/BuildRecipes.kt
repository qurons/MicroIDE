package com.microide.feature.build.local

import com.microide.feature.catalog.boards.BoardDefinition
import com.microide.feature.catalog.boards.BoardPlatform
import com.microide.feature.catalog.boards.UploadMethod
import com.microide.feature.usb.upload.FirmwareArtifact
import com.microide.feature.usb.upload.FlashRegion
import com.microide.feature.usb.upload.UploadProtocol

/** Flash / RAM usage reported after a successful link. */
data class MemoryUsage(val flashUsed: Long, val flashMax: Long, val ramUsed: Long, val ramMax: Long) {
    val flashPercent: Int get() = if (flashMax <= 0) 0 else ((flashUsed * 100) / flashMax).toInt()
    val ramPercent: Int get() = if (ramMax <= 0) 0 else ((ramUsed * 100) / ramMax).toInt()
}

/**
 * Per-platform compile/link/package commands, mirroring the `platform.txt` recipes of the Arduino cores.
 * Pure command construction (except [pack]), so the exact flags are unit-tested.
 */
internal interface BuildRecipe {
    val coreSourceDir: String
    val variantDir: String
    val libraryRoots: List<String>

    /** Identifies a compiled core archive (board + options + toolchain), used for the core.a cache. */
    val coreCacheKey: String

    fun prepare(host: BuildHost, buildDir: String) = Unit

    /** Commands run right before [link] (e.g. generating linker scripts with the C preprocessor). */
    fun prelink(buildDir: String): List<ToolInvocation> = emptyList()
    fun compile(source: String, objectFile: String, includeDirs: List<String>, workDir: String): ToolInvocation
    fun archive(archive: String, objects: List<String>, workDir: String): ToolInvocation
    fun link(objects: List<String>, coreArchive: String, elf: String, workDir: String): ToolInvocation
    fun size(elf: String, workDir: String): ToolInvocation
    fun parseSize(output: String, packagedBytes: Long): MemoryUsage
    suspend fun pack(host: BuildHost, elf: String, buildDir: String): FirmwareArtifact
}

internal fun sourceKind(path: String): String? = when (path.substringAfterLast('.', "").lowercase()) {
    "c" -> "c"
    "cpp", "cc", "cxx" -> "cpp"
    "s" -> "S"
    else -> null
}

private fun sanitize(value: String) = value.replace(Regex("[^A-Za-z0-9._-]"), "_")

/** Arduino AVR core 1.8.x `platform.txt`. */
internal class AvrRecipe(
    private val board: BoardDefinition,
    private val tc: InstalledToolchain,
) : BuildRecipe {
    private val lto = "lto" in tc.features
    override val coreSourceDir = "${tc.coreDir}/cores/${board.build.core}"
    override val variantDir = "${tc.coreDir}/variants/${board.build.variant}"
    override val libraryRoots = listOf("${tc.coreDir}/libraries")
    override val coreCacheKey = sanitize("${board.fqbn}-${board.build.fCpu}-${tc.version}-${if (lto) "lto" else "nolto"}")

    private val defines: List<String> = listOf(
        "-mmcu=${board.build.mcu}",
        "-DF_CPU=${board.build.fCpu}",
        "-DARDUINO=$ARDUINO_VERSION",
        "-DARDUINO_${board.boardDefine}",
        "-DARDUINO_ARCH_AVR",
    ) + board.build.extraFlags

    override fun compile(source: String, objectFile: String, includeDirs: List<String>, workDir: String): ToolInvocation {
        val includes = (listOf(coreSourceDir, variantDir) + includeDirs).map { "-I$it" }
        val (tool, flags) = when (sourceKind(source)) {
            "c" -> tc.tool("gcc") to listOf("-c", "-g", "-Os", "-w", "-std=gnu11", "-ffunction-sections", "-fdata-sections", "-MMD") +
                ltoFlags()
            "S" -> tc.tool("gcc") to listOf("-c", "-g", "-x", "assembler-with-cpp", "-MMD") + (if (lto) listOf("-flto") else emptyList())
            else -> tc.tool("g++") to listOf(
                "-c", "-g", "-Os", "-w", "-std=gnu++11", "-fpermissive", "-fno-exceptions", "-ffunction-sections",
                "-fdata-sections", "-fno-threadsafe-statics", "-Wno-error=narrowing", "-MMD",
            ) + ltoFlags()
        }
        return ToolInvocation(tool, flags + defines + includes + listOf(source, "-o", objectFile), workDir, tc.env)
    }

    private fun ltoFlags() = if (lto) listOf("-flto", "-fno-fat-lto-objects") else emptyList()

    override fun archive(archive: String, objects: List<String>, workDir: String) =
        ToolInvocation(tc.tool(if (lto) "gcc-ar" else "ar"), listOf("rcs", archive) + objects, workDir, tc.env)

    override fun link(objects: List<String>, coreArchive: String, elf: String, workDir: String) = ToolInvocation(
        tc.tool("gcc"),
        listOf("-w", "-Os", "-g") + (if (lto) listOf("-flto", "-fuse-linker-plugin") else emptyList()) +
            listOf("-Wl,--gc-sections", "-mmcu=${board.build.mcu}", "-o", elf) + objects + listOf(coreArchive, "-lm"),
        workDir,
        tc.env,
    )

    override fun size(elf: String, workDir: String) = ToolInvocation(tc.tool("size"), listOf("-A", elf), workDir, tc.env)

    override fun parseSize(output: String, packagedBytes: Long): MemoryUsage {
        val sections = parseSizeA(output)
        val flash = (sections[".text"] ?: 0) + (sections[".data"] ?: 0)
        val ram = (sections[".data"] ?: 0) + (sections[".bss"] ?: 0) + (sections[".noinit"] ?: 0)
        return MemoryUsage(flash, board.upload.maximumSize, ram, board.memory.ram.toLong())
    }

    override suspend fun pack(host: BuildHost, elf: String, buildDir: String): FirmwareArtifact {
        val hex = "$buildDir/sketch.hex"
        val result = host.exec(ToolInvocation(tc.tool("objcopy"), listOf("-O", "ihex", "-R", ".eeprom", elf, hex), buildDir, tc.env))
        if (!result.ok) throw BuildFailure("package", result.output)
        val bytes = host.readBytes(hex) ?: throw BuildFailure("package", "objcopy produced no $hex")
        return FirmwareArtifact(
            boardFqbn = board.fqbn,
            fileName = "sketch.hex",
            bytes = bytes,
            protocol = when (board.upload.method) {
                UploadMethod.STK500V2 -> UploadProtocol.AVR_STK500V2
                UploadMethod.AVR109 -> UploadProtocol.AVR_AVR109
                else -> UploadProtocol.AVR_STK500
            },
            uploadSpeed = board.upload.speed,
        )
    }

    companion object {
        const val ARDUINO_VERSION = "10607"
    }
}

/**
 * arduino-esp32 3.x `platform.txt`: flags come from the precompiled ESP-IDF in `esp32-arduino-libs/<mcu>/flags`
 * as `@file` response files (gcc reads them natively), images are produced by [EspImageBuilder].
 */
internal class Esp32Recipe(
    private val board: BoardDefinition,
    private val tc: InstalledToolchain,
    private val options: Map<String, String>,
    private val md5: (ByteArray) -> ByteArray,
    private val sha256: (ByteArray) -> ByteArray,
) : BuildRecipe {
    private val sdk = tc.sdkDir ?: throw BuildFailure("toolchain", "ESP32 SDK (esp32-arduino-libs/${board.build.mcu}) is not installed")
    private val bootMode = options["FlashMode"] ?: "qio"
    private val flashFreq = options["FlashFreq"] ?: "80m"
    private val flashSize = options["FlashSize"] ?: "4MB"
    private val psram = options["PSRAM"] ?: "disabled"
    private val cdcOnBoot = if (options["CDCOnBoot"] == "cdc") 1 else 0

    /** Image header mode: the ROM boots QIO/DIO parts in DIO, QOUT/DOUT parts in DOUT (boards.txt `flash_mode`). */
    private val headerMode = if (bootMode == "qio" || bootMode == "dio") "dio" else "dout"
    private val memoryType = "${bootMode}_${if (psram == "opi") "opi" else "qspi"}"

    override val coreSourceDir = "${tc.coreDir}/cores/${board.build.core}"
    override val variantDir = "${tc.coreDir}/variants/${board.build.variant}"
    override val libraryRoots = listOf("${tc.coreDir}/libraries")
    override val coreCacheKey = sanitize("${board.fqbn}-${options.entries.sortedBy { it.key }.joinToString("_") { "${it.key}=${it.value}" }}-${tc.version}")

    private var buildOpt = ""

    override fun prepare(host: BuildHost, buildDir: String) {
        buildOpt = "$buildDir/build_opt.h"
        if (!host.exists(buildOpt)) host.writeText(buildOpt, "")
    }

    private fun defines(): List<String> {
        val extra = when (board.platform) {
            BoardPlatform.ESP32S3 -> listOf("-DARDUINO_USB_MODE=1", "-DARDUINO_USB_CDC_ON_BOOT=$cdcOnBoot", "-DARDUINO_USB_MSC_ON_BOOT=0", "-DARDUINO_USB_DFU_ON_BOOT=0")
            BoardPlatform.ESP32C3 -> listOf("-DARDUINO_USB_MODE=1", "-DARDUINO_USB_CDC_ON_BOOT=$cdcOnBoot")
            else -> listOf("-DARDUINO_USB_CDC_ON_BOOT=0")
        }
        return listOf(
            "-DF_CPU=${board.build.fCpu}",
            "-DARDUINO=${AvrRecipe.ARDUINO_VERSION}",
            "-DARDUINO_${board.boardDefine}",
            "-DARDUINO_ARCH_ESP32",
            "-DARDUINO_BOARD=\"${board.boardDefine}\"",
            "-DARDUINO_VARIANT=\"${board.build.variant}\"",
            "-DARDUINO_PARTITION_default",
            "-DARDUINO_HOST_OS=\"android\"",
            "-DARDUINO_FQBN=\"${board.fqbn}\"",
            "-DESP32=ESP32",
            "-DCORE_DEBUG_LEVEL=0",
            "-DARDUINO_RUNNING_CORE=1",
            "-DARDUINO_EVENT_RUNNING_CORE=1",
        ) + extra + (if (psram != "disabled") listOf("-DBOARD_HAS_PSRAM") else emptyList()) +
            listOf("@$sdk/flags/defines")
    }

    override fun compile(source: String, objectFile: String, includeDirs: List<String>, workDir: String): ToolInvocation {
        val kind = sourceKind(source)
        val (tool, flags) = when (kind) {
            "c" -> tc.tool("gcc") to listOf("-MMD", "-c", "@$sdk/flags/c_flags", "-w", "-Os")
            "S" -> tc.tool("gcc") to listOf("-MMD", "-c", "-x", "assembler-with-cpp", "@$sdk/flags/S_flags", "-w", "-Os")
            else -> tc.tool("g++") to listOf("-MMD", "-c", "@$sdk/flags/cpp_flags", "-w", "-Os")
        }
        val includes = listOf("-iprefix", "$sdk/include/", "@$sdk/flags/includes", "-I$sdk/$memoryType/include") +
            (listOf(coreSourceDir, variantDir) + includeDirs).map { "-I$it" }
        return ToolInvocation(tool, flags + defines() + includes + listOf("@$buildOpt", source, "-o", objectFile), workDir, tc.env)
    }

    override fun archive(archive: String, objects: List<String>, workDir: String) =
        ToolInvocation(tc.tool("ar"), listOf("cr", archive) + objects, workDir, tc.env)

    override fun link(objects: List<String>, coreArchive: String, elf: String, workDir: String) = ToolInvocation(
        tc.tool("g++"),
        listOf(
            "-Wl,--Map=$workDir/sketch.map",
            "-L$sdk/lib", "-L$sdk/ld", "-L$sdk/$memoryType",
            "-Wl,--wrap=esp_panic_handler",
            "@$sdk/flags/ld_flags", "@$sdk/flags/ld_scripts",
            "-Wl,--start-group",
        ) + objects + listOf(coreArchive, "@$sdk/flags/ld_libs", "-Wl,--end-group", "-Wl,-EL", "-o", elf),
        workDir,
        tc.env,
    )

    override fun size(elf: String, workDir: String) = ToolInvocation(tc.tool("size"), listOf("-A", elf), workDir, tc.env)

    override fun parseSize(output: String, packagedBytes: Long): MemoryUsage {
        val sections = parseSizeA(output)
        val ram = listOf(".dram0.data", ".dram0.bss", ".noinit", ".dram1.data", ".dram1.bss").sumOf { sections[it] ?: 0L }
        return MemoryUsage(packagedBytes, board.upload.maximumSize, ram, board.memory.ram.toLong())
    }

    override suspend fun pack(host: BuildHost, elf: String, buildDir: String): FirmwareArtifact {
        val elfBytes = host.readBytes(elf) ?: throw BuildFailure("package", "missing $elf")
        val target = EspImageTarget.forMcu(board.build.mcu, headerMode, flashFreq, flashSize)
        val app = try {
            EspImageBuilder(target, sha256).build(elfBytes, elfShaOffset = 0xB0)
        } catch (e: IllegalArgumentException) {
            throw BuildFailure("package", "elf2image: ${e.message}")
        } catch (e: IllegalStateException) {
            throw BuildFailure("package", "elf2image: ${e.message}")
        }
        host.writeBytes("$buildDir/sketch.bin", app)

        val bootloader = run {
            val prebuilt = host.readBytes("$sdk/bin/bootloader_${bootMode}_$flashFreq.bin")
            prebuilt ?: host.readBytes("$sdk/bin/bootloader_${bootMode}_$flashFreq.elf")?.let {
                EspImageBuilder(target, sha256).build(it)
            } ?: throw BuildFailure("package", "bootloader_${bootMode}_$flashFreq.elf not found in $sdk/bin")
        }
        val csv = host.readText("${tc.coreDir}/tools/partitions/default.csv")
            ?: throw BuildFailure("package", "tools/partitions/default.csv not found in the ESP32 core")
        val partitions = PartitionTable.parse(csv)
        val appPartition = PartitionTable.firstApp(partitions) ?: throw BuildFailure("package", "no app partition in default.csv")
        if (app.size > appPartition.size) {
            throw BuildFailure("size", "Sketch is ${app.size} bytes; the app partition holds ${appPartition.size} bytes")
        }
        val bootApp0 = host.readBytes("${tc.coreDir}/tools/partitions/boot_app0.bin")
        val bootloaderOffset = if (board.platform == BoardPlatform.ESP32) 0x1000 else 0x0

        val regions = buildList {
            add(FlashRegion(bootloaderOffset, "bootloader", bootloader))
            add(FlashRegion(0x8000, "partitions", PartitionTable.toBinary(partitions, md5)))
            if (bootApp0 != null) add(FlashRegion(0xE000, "boot_app0", bootApp0))
            add(FlashRegion(appPartition.offset, "app", app))
        }
        return FirmwareArtifact(
            boardFqbn = board.fqbn,
            fileName = "sketch.bin",
            bytes = app,
            protocol = UploadProtocol.ESP_SERIAL,
            regions = regions,
            uploadSpeed = board.upload.speed,
        )
    }
}

/**
 * esp8266 Arduino core 3.1.x `platform.txt` (NONOS SDK 2.2.x, lwIP v2 low memory, VTABLES in flash,
 * 32 KiB IRAM + 32 KiB cache). The flash image is produced by [Esp8266ImageBuilder] (port of `elf2bin.py`).
 */
internal class Esp8266Recipe(
    private val board: BoardDefinition,
    private val tc: InstalledToolchain,
    private val options: Map<String, String>,
) : BuildRecipe {
    private val sdk = tc.sdkDir ?: "${tc.coreDir}/tools/sdk"
    private val flashMode = options["FlashMode"] ?: if (board.build.variant == "generic") "dout" else "dio"
    private val flashFreq = options["FlashFreq"] ?: "40"
    private val layout: FlashLayout = FlashLayout.of(options["eesz"] ?: defaultLayout())

    override val coreSourceDir = "${tc.coreDir}/cores/${board.build.core}"
    override val variantDir = "${tc.coreDir}/variants/${board.build.variant}"
    override val libraryRoots = listOf("${tc.coreDir}/libraries")
    override val coreCacheKey = sanitize("${board.fqbn}-${options.entries.sortedBy { it.key }.joinToString("_") { "${it.key}=${it.value}" }}-${tc.version}")

    private var generatedDir = ""

    private fun defaultLayout() = if (board.memory.flash >= 4 * 1024 * 1024) "4M2M" else "1M64"

    override fun prepare(host: BuildHost, buildDir: String) {
        generatedDir = "$buildDir/core"
        host.mkdirs(generatedDir)
        host.mkdirs("$buildDir/ld")
        // Normally written by the core's makecorever.py hook.
        host.writeText(
            "$generatedDir/core_version.h",
            "#define ARDUINO_ESP8266_GIT_VER 0x00000000\n" +
                "#define ARDUINO_ESP8266_GIT_DESC $CORE_VERSION\n" +
                "#define ARDUINO_ESP8266_RELEASE_${CORE_VERSION.replace('.', '_')}\n" +
                "#define ARDUINO_ESP8266_RELEASE \"${CORE_VERSION.replace('.', '_')}\"\n",
        )
    }

    private fun defines(): List<String> = listOf(
        "-D__ets__", "-DICACHE_FLASH", "-U__STRICT_ANSI__", "-D_GNU_SOURCE", "-DESP8266",
        "-DNONOSDK22x_190703=1", "-DMMU_IRAM_SIZE=0x8000", "-DMMU_ICACHE_SIZE=0x8000",
        "-DLWIP_OPEN_SRC", "-DTCP_MSS=536", "-DLWIP_FEATURES=1", "-DLWIP_IPV6=0",
        "-DVTABLES_IN_FLASH",
        "-DF_CPU=${board.build.fCpu}",
        "-DARDUINO=${AvrRecipe.ARDUINO_VERSION}",
        "-DARDUINO_${board.boardDefine}",
        "-DARDUINO_ARCH_ESP8266",
        "-DARDUINO_BOARD=\"${board.boardDefine}\"",
        "-DARDUINO_BOARD_ID=\"${board.fqbn.substringAfterLast(':')}\"",
        "-DFLASHMODE_${flashMode.uppercase()}",
    )

    private fun sdkIncludes(): List<String> = listOf(
        "-I$sdk/include", "-I$sdk/lwip2/include", "-I$sdk/libc/xtensa-lx106-elf/include", "-I$generatedDir",
    )

    override fun compile(source: String, objectFile: String, includeDirs: List<String>, workDir: String): ToolInvocation {
        val (tool, flags) = when (sourceKind(source)) {
            "c" -> tc.tool("gcc") to listOf(
                "-c", "-w", "-Werror=return-type", "-Os", "-g", "-free", "-fipa-pta", "-Wpointer-arith",
                "-Wno-implicit-function-declaration", "-Wl,-EL", "-fno-inline-functions", "-nostdlib", "-mlongcalls",
                "-mtext-section-literals", "-falign-functions=4", "-MMD", "-std=gnu17", "-ffunction-sections",
                "-fdata-sections", "-fno-exceptions",
            )
            "S" -> tc.tool("gcc") to listOf("-c", "-g", "-x", "assembler-with-cpp", "-MMD", "-mlongcalls")
            else -> tc.tool("g++") to listOf(
                "-c", "-w", "-Werror=return-type", "-Os", "-g", "-free", "-fipa-pta", "-mlongcalls",
                "-mtext-section-literals", "-fno-rtti", "-falign-functions=4", "-std=gnu++17", "-MMD",
                "-ffunction-sections", "-fdata-sections", "-fno-exceptions",
            )
        }
        val includes = sdkIncludes() + (listOf(coreSourceDir, variantDir) + includeDirs).map { "-I$it" }
        return ToolInvocation(tool, flags + defines() + includes + listOf(source, "-o", objectFile), workDir, tc.env)
    }

    override fun archive(archive: String, objects: List<String>, workDir: String) =
        ToolInvocation(tc.tool("ar"), listOf("cru", archive) + objects, workDir, tc.env)

    /** platform.txt `recipe.hooks.linking.prelink.1`: preprocess the common linker script for this MMU setup. */
    override fun prelink(buildDir: String): List<ToolInvocation> = listOf(
        ToolInvocation(
            tc.tool("gcc"),
            listOf(
                "-CC", "-E", "-P", "-DVTABLES_IN_FLASH", "-DMMU_IRAM_SIZE=0x8000", "-DMMU_ICACHE_SIZE=0x8000",
                "$sdk/ld/eagle.app.v6.common.ld.h", "-o", "$buildDir/ld/local.eagle.app.v6.common.ld",
            ),
            buildDir,
            tc.env,
        ),
    )

    override fun link(objects: List<String>, coreArchive: String, elf: String, workDir: String) = ToolInvocation(
        tc.tool("g++"),
        listOf(
            "-fno-exceptions", "-Wl,-Map", "-Wl,$workDir/sketch.map",
            "-g", "-w", "-Os", "-nostdlib", "-Wl,--no-check-sections", "-u", "app_entry", "-Wl,-static",
            "-L$sdk/lib", "-L$sdk/lib/NONOSDK22x_190703", "-L$workDir/ld", "-L$sdk/ld",
            "-L$sdk/libc/xtensa-lx106-elf/lib",
            "-T${layout.linkerScript}",
            "-Wl,--gc-sections", "-Wl,-wrap,system_restart_local", "-Wl,-wrap,spi_flash_read",
            "-o", elf, "-Wl,--start-group",
        ) + objects + listOf(
            coreArchive,
            "-lhal", "-lphy", "-lpp", "-lnet80211", "-llwip2-536-feat", "-lwpa", "-lcrypto", "-lmain", "-lwps",
            "-lbearssl", "-lespnow", "-lsmartconfig", "-lairkiss", "-lwpa2", "-lstdc++", "-lm", "-lc", "-lgcc",
            "-Wl,--end-group", "-L$workDir",
        ),
        workDir,
        tc.env,
    )

    override fun size(elf: String, workDir: String) = ToolInvocation(tc.tool("size"), listOf("-A", elf), workDir, tc.env)

    override fun parseSize(output: String, packagedBytes: Long): MemoryUsage {
        val sections = parseSizeA(output)
        val ram = listOf(".data", ".rodata", ".bss").sumOf { sections[it] ?: 0L }
        return MemoryUsage(packagedBytes, layout.maximumSketchSize, ram, board.memory.ram.toLong())
    }

    override suspend fun pack(host: BuildHost, elf: String, buildDir: String): FirmwareArtifact {
        val appElf = host.readBytes(elf) ?: throw BuildFailure("package", "missing $elf")
        val eboot = host.readBytes("${tc.coreDir}/bootloaders/eboot/eboot.elf")
            ?: throw BuildFailure("package", "bootloaders/eboot/eboot.elf not found in the ESP8266 core")
        val image = try {
            Esp8266ImageBuilder(flashMode, flashFreq, layout.flashSize).build(eboot, appElf)
        } catch (e: IllegalArgumentException) {
            throw BuildFailure("package", "elf2bin: ${e.message}")
        }
        host.writeBytes("$buildDir/sketch.bin", image)
        return FirmwareArtifact(
            boardFqbn = board.fqbn,
            fileName = "sketch.bin",
            bytes = image,
            protocol = UploadProtocol.ESP_SERIAL,
            regions = listOf(FlashRegion(0x0, "app", image)),
            uploadSpeed = board.upload.speed,
        )
    }

    /** boards.txt `menu.eesz` entries: linker script + flash size + sketch limit. */
    data class FlashLayout(val id: String, val flashSize: String, val linkerScript: String, val maximumSketchSize: Long) {
        companion object {
            private val all = listOf(
                FlashLayout("1M", "1M", "eagle.flash.1m.ld", 1023984),
                FlashLayout("1M64", "1M", "eagle.flash.1m64.ld", 958448),
                FlashLayout("1M128", "1M", "eagle.flash.1m128.ld", 892912),
                FlashLayout("1M256", "1M", "eagle.flash.1m256.ld", 761840),
                FlashLayout("2M", "2M", "eagle.flash.2m.ld", 1044464),
                FlashLayout("2M64", "2M", "eagle.flash.2m64.ld", 1044464),
                FlashLayout("2M128", "2M", "eagle.flash.2m128.ld", 1044464),
                FlashLayout("2M256", "2M", "eagle.flash.2m256.ld", 1044464),
                FlashLayout("2M512", "2M", "eagle.flash.2m512.ld", 1044464),
                FlashLayout("2M1M", "2M", "eagle.flash.2m1m.ld", 1044464),
                FlashLayout("4M", "4M", "eagle.flash.4m.ld", 1044464),
                FlashLayout("4M1M", "4M", "eagle.flash.4m1m.ld", 1044464),
                FlashLayout("4M2M", "4M", "eagle.flash.4m2m.ld", 1044464),
                FlashLayout("4M3M", "4M", "eagle.flash.4m3m.ld", 1044464),
            ).associateBy { it.id }

            fun of(id: String): FlashLayout = all[id] ?: throw BuildFailure("board", "unknown ESP8266 flash layout '$id'")
        }
    }

    companion object {
        const val CORE_VERSION = "3.1.2"
    }
}

/** Parses `size -A` output into section name → bytes. */
internal fun parseSizeA(output: String): Map<String, Long> =
    output.lineSequence().mapNotNull { line ->
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size >= 2 && parts[0].startsWith(".")) parts[1].toLongOrNull()?.let { parts[0] to it } else null
    }.toMap()

/** A build stage failed; [log] is the tool output shown to the user. */
class BuildFailure(val stage: String, val log: String) : RuntimeException("$stage: $log")
