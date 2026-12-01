package com.appointmentscheduler.support;

import java.nio.file.Files;
import java.nio.file.Path;

/** Locates monorepo root (parent of {@code backend/}) for specs and contracts. */
public final class RepoLayout {

    private RepoLayout() {}

    public static Path repoRoot() {
        Path dir = Path.of("").toAbsolutePath().normalize();
        while (dir != null) {
            if (Files.isDirectory(dir.resolve("specs/001-unified-service-scheduler"))) {
                return dir;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException(
                "Could not find specs/001-unified-service-scheduler by walking up from cwd");
    }

    public static Path featureSpecDir() {
        return repoRoot().resolve("specs/001-unified-service-scheduler");
    }
}