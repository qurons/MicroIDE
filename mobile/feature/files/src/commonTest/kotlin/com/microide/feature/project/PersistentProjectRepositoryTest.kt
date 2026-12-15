package com.microide.feature.project

import com.microide.core.common.result.AppResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class PersistentProjectRepositoryTest {

    @Test
    fun `persists projects across repository restarts and preserves recent ordering`() {
        var backingJson: String? = null
        val repo1 = PersistentProjectRepository({ backingJson }, { backingJson = it })

        assertIs<AppResult.Success<Project>>(repo1.create("p1", "BlinkUno", "arduino:avr:uno", null, 100L))
        assertIs<AppResult.Success<Project>>(repo1.create("p2", "SensorS3", "esp32:esp32:esp32s3", "DHT22", 200L))
        assertIs<AppResult.Success<Project>>(repo1.open("p1", 300L))

        // Simulate app restart with a fresh repository reading the persisted JSON.
        val repo2 = PersistentProjectRepository({ backingJson }, { backingJson = it })
        val recent = repo2.listRecent()
        assertEquals(listOf("p1", "p2"), recent.map { it.id })
        assertEquals("esp32:esp32:esp32s3", repo2.get("p2")?.manifest?.boardFqbn)

        assertIs<AppResult.Success<Unit>>(repo2.delete("p1"))
        val repo3 = PersistentProjectRepository({ backingJson }, { backingJson = it })
        assertNull(repo3.get("p1"))
        assertEquals(listOf("p2"), repo3.listRecent().map { it.id })
    }
}
