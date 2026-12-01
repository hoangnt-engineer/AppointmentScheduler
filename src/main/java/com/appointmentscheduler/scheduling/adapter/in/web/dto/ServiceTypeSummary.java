package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import com.appointmentscheduler.scheduling.application.ServiceTypeCatalogItem;
import java.util.UUID;

public record ServiceTypeSummary(UUID id, String name, int durationMinutes) {

    public static ServiceTypeSummary from(ServiceTypeCatalogItem item) {
        return new ServiceTypeSummary(item.id(), item.name(), item.durationMinutes());
    }
}