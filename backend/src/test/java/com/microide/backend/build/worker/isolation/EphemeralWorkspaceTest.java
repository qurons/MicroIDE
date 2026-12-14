package com.microide.backend.build.worker.isolation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class EphemeralWorkspaceTest {

    @Test
    void closeRemovesWorkspaceAndContents() throws Exception {
        EphemeralWorkspace workspace = EphemeralWorkspace.create();
        Path root = workspace.root();
        Files.writeString(root.resolve("firmware.bin"), "bytes");
        Files.createDirectory(root.resolve("sub"));
        assertTrue(Files.exists(root));

        workspace.close();
        assertFalse(Files.exists(root));
    }

    @Test
    void workspaceIsCleanedUpEvenWhenBodyThrows() {
        Path[] captured = new Path[1];
        assertThrows(RuntimeException.class, () -> {
            try (EphemeralWorkspace workspace = EphemeralWorkspace.create()) {
                captured[0] = workspace.root();
                throw new RuntimeException("compile blew up");
            }
        });
        assertFalse(Files.exists(captured[0])); // deleted despite the exception
    }
}
