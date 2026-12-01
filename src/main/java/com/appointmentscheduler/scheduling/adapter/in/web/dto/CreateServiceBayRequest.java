package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateServiceBayRequest(@NotBlank @Size(max = 64) String code) {}