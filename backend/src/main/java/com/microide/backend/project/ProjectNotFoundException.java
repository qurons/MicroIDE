package com.microide.backend.project;

/** 404 — project not found or not visible to the caller (no existence leak across owners) (MI-140). */
class ProjectNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    ProjectNotFoundException() {
        super("project not found");
    }
}
