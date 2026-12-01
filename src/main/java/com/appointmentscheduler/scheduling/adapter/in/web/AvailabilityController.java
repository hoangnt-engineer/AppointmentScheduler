package com.appointmentscheduler.scheduling.adapter.in.web;

import com.appointmentscheduler.scheduling.adapter.in.web.dto.AvailabilityCheckResponse;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.AvailabilityRangeResponse;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.AvailabilitySlot;
import com.appointmentscheduler.scheduling.application.FindAvailabilityService;
import com.appointmentscheduler.scheduling.application.FindAvailabilityService.AvailabilityCheckOutcome;
import com.appointmentscheduler.scheduling.application.FindAvailabilityService.BookableSlot;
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
                        .map(AvailabilityController::toSlot)
                        .toList();
        return new AvailabilityRangeResponse(slots);
    }

    @GetMapping("/{dealershipId}/availability/check")
    AvailabilityCheckResponse checkAvailability(
            @PathVariable UUID dealershipId,
            @RequestParam UUID serviceTypeId,
            @RequestParam Instant startTime) {
        AvailabilityCheckOutcome outcome =
                findAvailabilityService.checkSlot(dealershipId, serviceTypeId, startTime);
        if (!outcome.bookable()) {
            return new AvailabilityCheckResponse(false, null, null, null, null);
        }
        return new AvailabilityCheckResponse(
                true,
                outcome.startTime(),
                outcome.endTime(),
                outcome.technicianId(),
                outcome.serviceBayId());
    }

    private static AvailabilitySlot toSlot(BookableSlot bookable) {
        return new AvailabilitySlot(
                bookable.interval().start(),
                bookable.interval().end(),
                bookable.pair().technicianId(),
                bookable.pair().serviceBayId());
    }
}