package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeEntity;
import java.util.UUID;

public record ServiceTypeCatalogItem(UUID id, String name, int durationMinutes) {

    public static ServiceTypeCatalogItem fromEntity(ServiceTypeEntity entity) {
        return new ServiceTypeCatalogItem(entity.getId(), entity.getCode(), entity.getDurationMinutes());
    }
}