package com.appointmentscheduler.support;

import java.util.UUID;

/**
 * Fixed demo identifiers shared with {@code V2__demo_seed.sql} and the README.
 * Sorted so {@code ORDER BY id ASC} matches the auto-assign demo narrative:
 * technician {@link #TECHNICIAN_1} before {@link #TECHNICIAN_2},
 * bay {@link #BAY_1} before {@link #BAY_2}.
 */
public final class DemoIds {

    public static final UUID DEALERSHIP = UUID.fromString("550e8400-e29b-41d4-a716-446655440010");

    public static final UUID CUSTOMER = UUID.fromString("550e8400-e29b-41d4-a716-446655440021");
    public static final UUID CUSTOMER_2 = UUID.fromString("550e8400-e29b-41d4-a716-446655440022");


    public static final UUID VEHICLE = UUID.fromString("550e8400-e29b-41d4-a716-446655440031");
    public static final UUID VEHICLE_2 = UUID.fromString("550e8400-e29b-41d4-a716-446655440032");

    public static final UUID SERVICE_TYPE_OIL = UUID.fromString("550e8400-e29b-41d4-a716-446655440041");
    public static final UUID SERVICE_TYPE_DIESEL = UUID.fromString("550e8400-e29b-41d4-a716-446655440042");

    public static final UUID TECHNICIAN_1 = UUID.fromString("550e8400-e29b-41d4-a716-446655440051");
    public static final UUID TECHNICIAN_2 = UUID.fromString("550e8400-e29b-41d4-a716-446655440052");

    public static final UUID BAY_1 = UUID.fromString("550e8400-e29b-41d4-a716-446655440061");
    public static final UUID BAY_2 = UUID.fromString("550e8400-e29b-41d4-a716-446655440062");

    public static final UUID SKILL_OIL = UUID.fromString("550e8400-e29b-41d4-a716-446655440071");
    public static final UUID SKILL_DIESEL = UUID.fromString("550e8400-e29b-41d4-a716-446655440072");

    private DemoIds() {
    }
}
