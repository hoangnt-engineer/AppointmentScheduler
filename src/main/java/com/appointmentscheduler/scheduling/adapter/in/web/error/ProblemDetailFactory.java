package com.appointmentscheduler.scheduling.adapter.in.web.error;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

public final class ProblemDetailFactory {

    private static final URI DEFAULT_TYPE = URI.create("about:blank");

    private ProblemDetailFactory() {}

    public static ProblemDetail create(HttpStatus status, String errorCode, String detailMessage) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detailMessage);
        problem.setType(DEFAULT_TYPE);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", errorCode);
        return problem;
    }
}