package com.appointmentscheduler.scheduling.adapter.in.web;

import com.appointmentscheduler.scheduling.adapter.in.web.dto.CreateServiceBayRequest;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.PatchTechnicianRequest;
import com.appointmentscheduler.scheduling.application.AdminResourceService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** US5 backlog stub admin APIs (T110). Hidden from normative openapi contract. */
@Hidden
@RestController
@RequestMapping("/api/v1/admin/dealerships/{dealershipId}")
public class AdminResourceController {

    private final AdminResourceService adminResourceService;

    public AdminResourceController(AdminResourceService adminResourceService) {
        this.adminResourceService = adminResourceService;
    }

    @PostMapping(path = "/service-bays", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    AdminResourceService.ServiceBayAdminStub createServiceBay(
            @PathVariable UUID dealershipId, @Valid @RequestBody CreateServiceBayRequest request) {
        return adminResourceService.createServiceBay(dealershipId, request.code());
    }

    @PatchMapping(
            path = "/technicians/{technicianId}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    AdminResourceService.TechnicianAdminStub patchTechnician(
            @PathVariable UUID dealershipId,
            @PathVariable UUID technicianId,
            @Valid @RequestBody PatchTechnicianRequest request) {
        return adminResourceService.patchTechnician(dealershipId, technicianId, request.active());
    }
}