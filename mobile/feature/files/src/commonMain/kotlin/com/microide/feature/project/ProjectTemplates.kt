package com.microide.feature.project

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.feature.files.FileError
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.files.ProjectFileStore

/** Starter project template with board architecture compatibility metadata (MI-024). */
data class ProjectTemplate(
    val id: String,
    val title: String,
    val description: String,
    val framework: String,
    val defaultBoardFqbn: String,
    val compatibleArchitectures: Set<String>,
    val files: Map<String, String>,
) {
    /** Checks whether [boardFqbn] (`vendor:arch:board`) is compatible with this template. */
    fun isCompatibleWith(boardFqbn: String): Boolean {
        val parts = boardFqbn.split(':')
        if (parts.size < 3) return false
        val arch = parts[1].lowercase()
        return "*" in compatibleArchitectures || arch in compatibleArchitectures
    }
}

object ProjectTemplates {

    val Blink = ProjectTemplate(
        id = "blink",
        title = "Blink LED",
        description = "Toggles the built-in LED every 500 ms.",
        framework = "arduino",
        defaultBoardFqbn = "arduino:avr:uno",
        compatibleArchitectures = setOf("avr", "esp32"),
        files = mapOf(
            "src/main.ino" to """
                void setup() {
                  pinMode(LED_BUILTIN, OUTPUT);
                }

                void loop() {
                  digitalWrite(LED_BUILTIN, HIGH);
                  delay(500);
                  digitalWrite(LED_BUILTIN, LOW);
                  delay(500);
                }
            """.trimIndent() + "\n",
        ),
    )

    val SerialEcho = ProjectTemplate(
        id = "serial-echo",
        title = "Serial Monitor Echo",
        description = "Initializes 115200 baud UART and echoes received lines.",
        framework = "arduino",
        defaultBoardFqbn = "arduino:avr:uno",
        compatibleArchitectures = setOf("avr", "esp32"),
        files = mapOf(
            "src/main.ino" to """
                void setup() {
                  Serial.begin(115200);
                  Serial.println("MicroIDE Serial Ready");
                }

                void loop() {
                  if (Serial.available()) {
                    Serial.write(Serial.read());
                  }
                }
            """.trimIndent() + "\n",
        ),
    )

    val Esp32S3Starter = ProjectTemplate(
        id = "esp32-s3-starter",
        title = "ESP32-S3 Starter",
        description = "USB CDC serial banner + chip info for ESP32-S3 Dev Module.",
        framework = "arduino",
        defaultBoardFqbn = "esp32:esp32:esp32s3",
        compatibleArchitectures = setOf("esp32"),
        files = mapOf(
            "src/main.ino" to """
                #include <Arduino.h>

                void setup() {
                  Serial.begin(115200);
                  delay(200);
                  Serial.printf("ESP32-S3 chip rev %d, free heap %u bytes\n",
                                ESP.getChipRevision(), ESP.getFreeHeap());
                }

                void loop() {
                  delay(1000);
                }
            """.trimIndent() + "\n",
            "include/config.h" to "#pragma once\n#define APP_BAUD_RATE 115200\n",
        ),
    )

    val all: List<ProjectTemplate> = listOf(Blink, SerialEcho, Esp32S3Starter)

    fun byId(id: String): ProjectTemplate? = all.firstOrNull { it.id == id }

    /**
     * Instantiates a new project from [template] into [repository] and populates its source files +
     * `microide.json` manifest in [fileStore]. Rejects incompatible board FQBNs before mutating state.
     */
    fun instantiate(
        repository: ProjectRepository,
        fileStore: ProjectFileStore,
        template: ProjectTemplate,
        projectId: String,
        projectName: String,
        boardFqbn: String = template.defaultBoardFqbn,
        nowMillis: Long,
    ): AppResult<Project> {
        if (!template.isCompatibleWith(boardFqbn)) {
            return AppResult.failure(
                AppError.Validation(
                    "boardFqbn",
                    "incompatible_template_board",
                    "Template '${template.id}' is not compatible with $boardFqbn",
                ),
            )
        }
        val created = when (val res = repository.create(projectId, projectName, boardFqbn, template.description, nowMillis)) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return res
        }
        val manifestPath = FilePath.of(ProjectManifest.MANIFEST_FILENAME)
        val manifestResult = createOrUpdate(fileStore, manifestPath, created.manifest.encodeJson())
        if (manifestResult is FileResult.Err) {
            return AppResult.failure(AppError.Conflict("file", manifestResult.error.name))
        }
        for ((path, content) in template.files) {
            val fileRes = createOrUpdate(fileStore, FilePath.of(path), content)
            if (fileRes is FileResult.Err) {
                return AppResult.failure(AppError.Conflict("file", fileRes.error.name))
            }
        }
        return AppResult.success(created)
    }

    private fun createOrUpdate(store: ProjectFileStore, path: FilePath, content: String): FileResult<Unit> =
        when (val created = store.createFile(path, content)) {
            is FileResult.Err -> if (created.error == FileError.ALREADY_EXISTS) store.write(path, content) else created
            is FileResult.Ok -> created
        }
}
