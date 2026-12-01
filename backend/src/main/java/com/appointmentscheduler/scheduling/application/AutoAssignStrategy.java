package com.appointmentscheduler.scheduling.application;

/** How the server picks a free technician–bay pair when the client omits both ids (FR-001). */
public enum AutoAssignStrategy {
    /** Legacy deterministic tie-break for demos and contract tests. */
    LOWEST,
    /** Spread concurrent attempts across free pairs. */
    RANDOM,
    /** Shop-floor style: prefer tech/bay with fewer confirmed jobs in the loaded window. */
    LEAST_LOADED
}