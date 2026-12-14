package com.microide.app.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WorkspaceTest {

    @Test
    fun featureIdsAreUnique() {
        val ids = Workspace.features.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun coversAllCoreCapabilities() {
        val ids = Workspace.features.map { it.id }.toSet()
        assertEquals(
            setOf("projects", "editor", "files", "build", "devices", "serial", "upload", "boards", "libraries", "account"),
            ids,
        )
    }

    @Test
    fun nothingIsAdvertisedAsAvailableBeforeItIsImplemented() {
        // Release gate: store/UI claims must match tested capabilities. Update when a feature ships.
        assertTrue(Workspace.byStatus(FeatureStatus.AVAILABLE).isEmpty())
    }
}
