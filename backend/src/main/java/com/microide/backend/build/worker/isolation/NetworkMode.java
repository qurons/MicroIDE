package com.microide.backend.build.worker.isolation;

/** Network egress mode for the build container (MI-112). Only {@link #NONE} is compliant. */
public enum NetworkMode {
    NONE,
    BRIDGE,
    HOST
}
