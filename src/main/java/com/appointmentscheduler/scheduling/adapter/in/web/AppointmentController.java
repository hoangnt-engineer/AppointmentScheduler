package com.appointmentscheduler.scheduling.adapter.in.web;

import com.appointmentscheduler.scheduling.adapter.in.web.dto.CreateAppointmentRequest;
import com.appointmentscheduler.scheduling.application.BookAppointmentCommand;
import com.appointmentscheduler.scheduling.application.BookAppointmentResult;
import com.appointmentscheduler.scheduling.application.BookAppointmentService;
import com.appointmentscheduler.scheduling.application.IdempotencyService;
import com.appointmentscheduler.scheduling.application.BookingIdempotencyContext;
import com.appointmentscheduler.scheduling.application.IdempotencyPolicy;
import com.appointmentscheduler.scheduling.application.SchedulingProblemException;
import jakarta.validation.Valid;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/appointments")
public class AppointmentController {

    private final BookAppointmentService bookAppointmentService;
    private final IdempotencyService idempotencyService;

    public AppointmentController(
            BookAppointmentService bookAppointmentService, IdempotencyService idempotencyService) {
        this.bookAppointmentService = bookAppointmentService;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping
    ResponseEntity<String> create(
            @Valid @RequestBody CreateAppointmentRequest request,
            @RequestHeader(value = IdempotencyPolicy.REQUEST_HEADER, required = false) String idempotencyKey) {
        BookAppointmentCommand command = toCommand(request);
        Optional<String> activeKey = normalizeIdempotencyKey(idempotencyKey);

        if (activeKey.isPresent()) {
            String key = activeKey.get();
            String requestFingerprint = idempotencyService.computeRequestFingerprint(command);
            idempotencyService.rejectMismatchedFingerprint(key, requestFingerprint);
            Optional<String> cachedResponse = idempotencyService.findCachedResponseBody(key, requestFingerprint);
            if (cachedResponse.isPresent()) {
                return createdJson(cachedResponse.get());
            }
            return bookWithIdempotency(command, key, requestFingerprint);
        }

        return createdJson(bookAppointmentService.book(command).responseJson());
    }

    private ResponseEntity<String> bookWithIdempotency(
            BookAppointmentCommand command, String idempotencyKey, String requestFingerprint) {
        try {
            BookAppointmentResult result =
                    bookAppointmentService.book(
                            command, new BookingIdempotencyContext(idempotencyKey, requestFingerprint));
            return createdJson(result.responseJson());
        } catch (SchedulingProblemException exception) {
            if (exception.getStatus() == HttpStatus.CONFLICT
                    && "BOOKING_CONFLICT".equals(exception.getCode())) {
                Optional<String> replay =
                        idempotencyService.awaitReplayAfterConflict(idempotencyKey, requestFingerprint);
                if (replay.isPresent()) {
                    return createdJson(replay.get());
                }
            }
            throw exception;
        }
    }

    private static ResponseEntity<String> createdJson(String body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }

    private static BookAppointmentCommand toCommand(CreateAppointmentRequest request) {
        return new BookAppointmentCommand(
                request.vehicleId(),
                request.serviceTypeId(),
                request.dealershipId(),
                request.startTime(),
                request.customerId(),
                request.technicianId(),
                request.serviceBayId());
    }

    private static Optional<String> normalizeIdempotencyKey(String idempotencyKey) {
        if (!StringUtils.hasText(idempotencyKey)) {
            return Optional.empty();
        }
        String trimmed = idempotencyKey.trim();
        if (trimmed.length() > IdempotencyPolicy.MAX_KEY_LENGTH) {
            throw SchedulingProblemException.validationError(
                    "Idempotency-Key must be at most " + IdempotencyPolicy.MAX_KEY_LENGTH + " characters");
        }
        return Optional.of(trimmed);
    }
}