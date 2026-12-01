package com.appointmentscheduler.scheduling.adapter.in.web.problem;

import com.appointmentscheduler.scheduling.application.SchedulingProblemException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    ResponseEntity<ProblemDetail> onValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .orElse("Validation failed");
        return ResponseEntity.badRequest()
                .body(ProblemDetailFactory.create(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail));
    }

    @ExceptionHandler(SchedulingProblemException.class)
    ResponseEntity<ProblemDetail> onSchedulingProblem(SchedulingProblemException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(ProblemDetailFactory.create(ex.getStatus(), ex.getCode(), ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> onIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(ProblemDetailFactory.create(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", ex.getMessage()));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> onConstraint(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
                .findFirst()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .orElse("Validation failed");
        return ResponseEntity.badRequest()
                .body(ProblemDetailFactory.create(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> onUnhandled(Exception ex) {
        log.error("Unhandled scheduling error", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ProblemDetailFactory.create(
                        HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred"));
    }
}