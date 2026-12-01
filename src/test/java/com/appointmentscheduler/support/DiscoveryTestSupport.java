package com.appointmentscheduler.support;

import java.util.UUID;

public final class DiscoveryTestSupport {

    private static final String DEALERSHIP_BASE = "/api/v1/dealerships";

    private DiscoveryTestSupport() {}

    public static String dealershipPath(UUID dealershipId) {
        return DEALERSHIP_BASE + "/" + dealershipId;
    }

    public static String serviceTypesPath(UUID dealershipId) {
        return dealershipPath(dealershipId) + "/service-types";
    }
}