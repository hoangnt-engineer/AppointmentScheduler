package com.appointmentscheduler.scheduling.application;

import org.springframework.http.HttpStatus;

/** Domain-level booking failure mapped to RFC 7807 in the web adapter. */
public class SchedulingProblemException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public SchedulingProblemException(HttpStatus status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}