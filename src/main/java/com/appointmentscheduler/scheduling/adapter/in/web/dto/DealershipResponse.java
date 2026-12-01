package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import com.appointmentscheduler.scheduling.application.DealershipProfile;
import java.util.UUID;

public record DealershipResponse(UUID id, String name, String timeZone) {

    public static DealershipResponse from(DealershipProfile profile) {
        return new DealershipResponse(profile.id(), profile.name(), profile.timeZone());
    }
}