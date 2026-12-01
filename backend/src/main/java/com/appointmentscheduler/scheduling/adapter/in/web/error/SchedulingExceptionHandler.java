package com.appointmentscheduler.scheduling.adapter.in.web.error;

import com.appointmentscheduler.scheduling.application.SchedulingProblemException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.appointmentscheduler.scheduling")
public class SchedulingExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(SchedulingExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> onValidation(MethodArgumentNotValidException exception) {
        String detailMessage = exception.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .orElse("Validation failed");
        return ResponseEntity.badRequest()
                .body(ProblemDetailFactory.create(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detailMessage));
    }

    @ExceptionHandler(SchedulingProblemException.class)
    ResponseEntity<ProblemDetail> onSchedulingProblem(SchedulingProblemException exception) {
        return ResponseEntity.status(exception.getStatus())
                .body(ProblemDetailFactory.create(
                        exception.getStatus(), exception.getCode(), exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> onIllegalArgument(IllegalArgumentException exception) {
        return ResponseEntity.badRequest()
                .body(ProblemDetailFactory.create(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", exception.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> onDataIntegrity(DataIntegrityViolationException exception) {
        if (DatabaseConstraintSupport.isBookingOverlapViolation(exception)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ProblemDetailFactory.create(
                            HttpStatus.CONFLICT,
                            "BOOKING_CONFLICT",
                            "The requested slot is no longer available"));
        }
        log.warn("Data integrity violation", exception);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ProblemDetailFactory.create(
                        HttpStatus.CONFLICT, "BOOKING_CONFLICT", "The requested slot is no longer available"));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> onConstraintViolation(ConstraintViolationException exception) {
        String detailMessage = exception.getConstraintViolations().stream()
                .findFirst()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .orElse("Validation failed");
        return ResponseEntity.badRequest()
                .body(ProblemDetailFactory.create(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detailMessage));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> onUnhandled(Exception exception) {
        log.error("Unhandled scheduling error", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ProblemDetailFactory.create(
                        HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred"));
    }
}