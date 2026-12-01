package com.appointmentscheduler.config;

/** US4 backlog (T109): optional scope and audience checks when JWT is enabled. */
public final class OAuthSecuritySupport {

    public static final String BOOKING_SCOPE = "scheduling:book";
    public static final String ADMIN_SCOPE = "scheduling:admin";
    public static final String RESOURCE_AUDIENCE = "appointment-scheduler-api";
    public static final String MANAGER_DEALERSHIP_CLAIM = "manager_dealership_id";

    private OAuthSecuritySupport() {}
}