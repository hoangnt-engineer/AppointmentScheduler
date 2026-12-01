package com.appointmentscheduler.scheduling.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/** T079 — JPA pessimistic lock timeout is configured for booking transactions (FR-009). */
class LockTimeoutIT extends AbstractIntegrationTest {

    @Autowired Environment environment;

    @Test
    void lockTimeoutPropertyIsConfigured() {
        assertThat(environment.getProperty("spring.jpa.properties.jakarta.persistence.lock.timeout"))
                .isEqualTo("5000");
    }
}