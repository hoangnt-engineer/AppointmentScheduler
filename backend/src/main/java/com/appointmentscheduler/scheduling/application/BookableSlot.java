package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;

/** One auto-assigned bookable interval (query model). */
public record BookableSlot(ServiceInterval interval, TechnicianBayPair resourcePair) {}