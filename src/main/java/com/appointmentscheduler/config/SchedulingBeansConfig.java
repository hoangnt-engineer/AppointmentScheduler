package com.appointmentscheduler.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SchedulingBeansConfig {

    @Bean
    Clock systemClock() {
        return Clock.systemUTC();
    }
}