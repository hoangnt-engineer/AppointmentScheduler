package com.appointmentscheduler.scheduling.persistence;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

/** Verifies JPA entities and repositories map at startup (seq 005). */
class JpaRepositoriesContextIT extends AbstractIntegrationTest {

    @Test
    void applicationContextLoadsWithJpaRepositories() {
        // Hibernate maps persistence entities without startup failure.
    }
}