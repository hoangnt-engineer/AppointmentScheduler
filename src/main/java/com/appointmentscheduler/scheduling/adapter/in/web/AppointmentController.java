package com.appointmentscheduler.scheduling.adapter.in.web;

import com.appointmentscheduler.scheduling.adapter.in.web.dto.CreateAppointmentRequest;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.RescheduleAppointmentRequest;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import com.appointmentscheduler.scheduling.application.BookAppointmentCommand;
import com.appointmentscheduler.scheduling.application.BookAppointmentResult;
import com.appointmentscheduler.scheduling.application.BookAppointmentService;
import com.appointmentscheduler.scheduling.application.BookedAppointment;
import com.appointmentscheduler.scheduling.application.CancelAppointmentService;
import com.appointmentscheduler.scheduling.application.CustomerResolver;
import com.appointmentscheduler.scheduling.application.GetAppointmentService;
import com.appointmentscheduler.scheduling.application.ListAppointmentsService;
import com.appointmentscheduler.scheduling.application.IdempotencyService;
import com.appointmentscheduler.scheduling.application.BookingIdempotencyContext;
import com.appointmentscheduler.scheduling.application.IdempotencyPolicy;
import com.appointmentscheduler.scheduling.application.RescheduleAppointmentCommand;
import com.appointmentscheduler.scheduling.application.RescheduleAppointmentService;
import com.appointmentscheduler.scheduling.application.SchedulingProblemException;
import jakarta.validation.Valid;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/appointments")
public class AppointmentController {

    private final BookAppointmentService bookAppointmentService;
    private final GetAppointmentService getAppointmentService;
    private final CancelAppointmentService cancelAppointmentService;
    private final RescheduleAppointmentService rescheduleAppointmentService;
    private final IdempotencyService idempotencyService;
    private final ListAppointmentsService listAppointmentsService;
    private final CustomerResolver customerResolver;

    public AppointmentController(
            BookAppointmentService bookAppointmentService,
            GetAppointmentService getAppointmentService,
            CancelAppointmentService cancelAppointmentService,
            RescheduleAppointmentService rescheduleAppointmentService,
            IdempotencyService idempotencyService,
            ListAppointmentsService listAppointmentsService,
            CustomerResolver customerResolver) {
        this.bookAppointmentService = bookAppointmentService;
        this.getAppointmentService = getAppointmentService;
        this.cancelAppointmentService = cancelAppointmentService;
        this.rescheduleAppointmentService = rescheduleAppointmentService;
        this.idempotencyService = idempotencyService;
        this.listAppointmentsService = listAppointmentsService;
        this.customerResolver = customerResolver;
    }

    @GetMapping
    ResponseEntity<String> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID customerId) {
        UUID scopedCustomer = customerResolver.resolveForAppointmentList(customerId);
        AppointmentStatus statusFilter = parseOptionalStatus(status);
        return okJson(idempotencyService.serializeAppointmentList(
                listAppointmentsService.listForCustomer(scopedCustomer, statusFilter)));
    }

    @GetMapping("/{appointmentId}")
    ResponseEntity<String> get(@PathVariable UUID appointmentId) {
        BookedAppointment booked = getAppointmentService.get(appointmentId);
        return okJson(idempotencyService.serializeResponse(booked));
    }

    @PostMapping("/{appointmentId}/cancel")
    ResponseEntity<String> cancel(
            @PathVariable UUID appointmentId,
            @RequestHeader(value = IdempotencyPolicy.REQUEST_HEADER, required = false) String idempotencyKey) {
        Optional<String> activeKey = normalizeIdempotencyKey(idempotencyKey);
        if (activeKey.isEmpty()) {
            BookedAppointment booked = cancelAppointmentService.cancel(appointmentId);
            return okJson(idempotencyService.serializeResponse(booked));
        }

        String key = activeKey.get();
        String requestFingerprint = idempotencyService.computeCancelRequestFingerprint(appointmentId);
        idempotencyService.rejectMismatchedFingerprint(key, requestFingerprint);
        Optional<String> cachedResponse = idempotencyService.findCachedResponseBody(key, requestFingerprint);
        if (cachedResponse.isPresent()) {
            return okJson(cachedResponse.get());
        }
        return okJson(
                cancelAppointmentService.cancelAsJson(
                        appointmentId, new BookingIdempotencyContext(key, requestFingerprint)));
    }

    @PostMapping("/{appointmentId}/reschedule")
    ResponseEntity<String> reschedule(
            @PathVariable UUID appointmentId, @Valid @RequestBody RescheduleAppointmentRequest request) {
        RescheduleAppointmentCommand command =
                new RescheduleAppointmentCommand(
                        appointmentId, request.startTime(), request.technicianId(), request.serviceBayId());
        BookedAppointment booked = rescheduleAppointmentService.reschedule(command);
        return okJson(idempotencyService.serializeResponse(booked));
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

    private static ResponseEntity<String> okJson(String body) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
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

    private static AppointmentStatus parseOptionalStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        try {
            return AppointmentStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException invalid) {
            throw SchedulingProblemException.validationError(
                    "status must be CONFIRMED or CANCELLED");
        }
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