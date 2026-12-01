package com.appointmentscheduler.scheduling.adapter.in.web;

import com.appointmentscheduler.scheduling.adapter.in.web.dto.AvailabilityCheckResponse;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.AvailabilityRangeResponse;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.AvailabilitySlot;
import com.appointmentscheduler.scheduling.application.AvailabilityCheckResult;
import com.appointmentscheduler.scheduling.application.BookableSlot;
import com.appointmentscheduler.scheduling.application.FindAvailabilityService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dealerships")
public class AvailabilityController {

    private final FindAvailabilityService findAvailabilityService;

    public AvailabilityController(FindAvailabilityService findAvailabilityService) {
        this.findAvailabilityService = findAvailabilityService;
    }

    @GetMapping("/{dealershipId}/availability")
    AvailabilityRangeResponse listAvailability(
            @PathVariable UUID dealershipId,
            @RequestParam UUID serviceTypeId,
            @RequestParam Instant from,
            @RequestParam Instant to) {
        List<AvailabilitySlot> slots =
                findAvailabilityService.listBookableSlots(dealershipId, serviceTypeId, from, to).stream()
                        .map(AvailabilityController::toApiSlot)
                        .toList();
        return new AvailabilityRangeResponse(slots);
    }

    @GetMapping("/{dealershipId}/availability/check")
    AvailabilityCheckResponse checkAvailability(
            @PathVariable UUID dealershipId,
            @RequestParam UUID serviceTypeId,
            @RequestParam Instant startTime) {
        AvailabilityCheckResult result = findAvailabilityService.checkSlot(dealershipId, serviceTypeId, startTime);
        if (!result.bookable()) {
            return new AvailabilityCheckResponse(false, null, null, null, null);
        }
        return new AvailabilityCheckResponse(
                true,
                result.startTime(),
                result.endTime(),
                result.technicianId(),
                result.serviceBayId());
    }

    private static AvailabilitySlot toApiSlot(BookableSlot bookableSlot) {
        return new AvailabilitySlot(
                bookableSlot.interval().start(),
                bookableSlot.interval().end(),
                bookableSlot.resourcePair().technicianId(),
                bookableSlot.resourcePair().serviceBayId());
    }
}