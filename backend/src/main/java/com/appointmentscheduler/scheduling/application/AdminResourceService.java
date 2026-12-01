package com.appointmentscheduler.scheduling.application;

import java.util.UUID;
import org.springframework.stereotype.Service;

/** Thin US5 admin stubs (T110): no persistence; documents future manager CRUD. */
@Service
public class AdminResourceService {

    private final ManagerResolver managerResolver;

    public AdminResourceService(ManagerResolver managerResolver) {
        this.managerResolver = managerResolver;
    }

    public ServiceBayAdminStub createServiceBay(UUID dealershipId, String code) {
        managerResolver.requireManagerForDealership(dealershipId);
        return new ServiceBayAdminStub(UUID.randomUUID(), dealershipId, code, true);
    }

    public TechnicianAdminStub patchTechnician(UUID dealershipId, UUID technicianId, boolean active) {
        managerResolver.requireManagerForDealership(dealershipId);
        return new TechnicianAdminStub(technicianId, dealershipId, active);
    }

    public record ServiceBayAdminStub(UUID id, UUID dealershipId, String code, boolean active) {}

    public record TechnicianAdminStub(UUID id, UUID dealershipId, boolean active) {}
}