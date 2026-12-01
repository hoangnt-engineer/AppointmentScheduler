package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.DealershipEntity;
import java.util.UUID;

public record DealershipProfile(UUID id, String name, String timeZone) {

    public static DealershipProfile fromEntity(DealershipEntity entity) {
        return new DealershipProfile(entity.getId(), entity.getName(), entity.getTimezone());
    }
}