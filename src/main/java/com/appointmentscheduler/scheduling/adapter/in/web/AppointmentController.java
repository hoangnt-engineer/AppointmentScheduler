package com.appointmentscheduler.scheduling.adapter.in.web;

import com.appointmentscheduler.scheduling.adapter.in.web.dto.AppointmentResponse;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.CreateAppointmentRequest;
import com.appointmentscheduler.scheduling.application.BookAppointmentCommand;
import com.appointmentscheduler.scheduling.application.BookAppointmentService;
import com.appointmentscheduler.scheduling.application.IdempotencyService;
import com.appointmentscheduler.scheduling.application.PendingIdempotencyRecord;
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

    private static final int IDEMPOTENCY_KEY_MAX_LENGTH = 128;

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
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        BookAppointmentCommand command = toCommand(request);
        Optional<String> activeKey = normalizeIdempotencyKey(idempotencyKey);

        if (activeKey.isPresent()) {
            String key = activeKey.get();
            String fingerprint = idempotencyService.fingerprint(command);
            idempotencyService.assertKeyNotReusedWithDifferentBody(key, fingerprint);
            Optional<String> replay = idempotencyService.findReplayBody(key, fingerprint);
            if (replay.isPresent()) {
                return createdJson(replay.get());
            }
            return bookWithIdempotency(command, key, fingerprint);
        }

        return createdJson(serializeBook(command));
    }

    private ResponseEntity<String> bookWithIdempotency(
            BookAppointmentCommand command, String idempotencyKey, String fingerprint) {
        try {
            var entity =
                    bookAppointmentService.book(
                            command, new PendingIdempotencyRecord(idempotencyKey, fingerprint));
            String responseJson =
                    idempotencyService.serializeResponse(AppointmentResponse.fromEntity(entity));
            return createdJson(responseJson);
        } catch (SchedulingProblemException ex) {
            if (ex.getStatus() == HttpStatus.CONFLICT) {
                Optional<String> replay =
                        idempotencyService.awaitReplayAfterConflict(idempotencyKey, fingerprint);
                if (replay.isPresent()) {
                    return createdJson(replay.get());
                }
            }
            throw ex;
        }
    }

    private String serializeBook(BookAppointmentCommand command) {
        var entity = bookAppointmentService.book(command);
        return idempotencyService.serializeResponse(AppointmentResponse.fromEntity(entity));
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
        if (trimmed.length() > IDEMPOTENCY_KEY_MAX_LENGTH) {
            throw new SchedulingProblemException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Idempotency-Key must be at most 128 characters");
        }
        return Optional.of(trimmed);
    }
}