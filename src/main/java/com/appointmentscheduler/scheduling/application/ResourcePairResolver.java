package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.BayServiceTypeRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceBayRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceTypeSkillRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.TechnicianRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.TechnicianSkillRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceBayEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeSkillEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.TechnicianEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.TechnicianSkillEntity;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Resolves an explicit or auto-assigned technician–bay pair using {@link SchedulingPolicy} (FR-001, FR-010a).
 */
@Service
public class ResourcePairResolver {

    private final SchedulingPolicy schedulingPolicy;
    private final TechnicianRepository technicianRepository;
    private final ServiceBayRepository serviceBayRepository;
    private final TechnicianSkillRepository technicianSkillRepository;
    private final ServiceTypeSkillRepository serviceTypeSkillRepository;
    private final BayServiceTypeRepository bayServiceTypeRepository;
    private final AppointmentRepository appointmentRepository;

    public ResourcePairResolver(
            SchedulingPolicy schedulingPolicy,
            TechnicianRepository technicianRepository,
            ServiceBayRepository serviceBayRepository,
            TechnicianSkillRepository technicianSkillRepository,
            ServiceTypeSkillRepository serviceTypeSkillRepository,
            BayServiceTypeRepository bayServiceTypeRepository,
            AppointmentRepository appointmentRepository) {
        this.schedulingPolicy = schedulingPolicy;
        this.technicianRepository = technicianRepository;
        this.serviceBayRepository = serviceBayRepository;
        this.technicianSkillRepository = technicianSkillRepository;
        this.serviceTypeSkillRepository = serviceTypeSkillRepository;
        this.bayServiceTypeRepository = bayServiceTypeRepository;
        this.appointmentRepository = appointmentRepository;
    }

    public TechnicianBayPair resolve(
            UUID dealershipId,
            UUID serviceTypeId,
            ServiceInterval interval,
            UUID technicianId,
            UUID serviceBayId) {
        Objects.requireNonNull(dealershipId, "dealershipId");
        Objects.requireNonNull(serviceTypeId, "serviceTypeId");
        Objects.requireNonNull(interval, "interval");

        boolean autoAssign = technicianId == null && serviceBayId == null;
        if (!autoAssign) {
            return resolveExplicit(dealershipId, serviceTypeId, technicianId, serviceBayId);
        }
        return resolveAutoAssign(dealershipId, serviceTypeId, interval);
    }

    private TechnicianBayPair resolveExplicit(
            UUID dealershipId, UUID serviceTypeId, UUID technicianId, UUID serviceBayId) {
        TechnicianEntity technician =
                technicianRepository
                        .findById(technicianId)
                        .orElseThrow(() -> validationError("Unknown technicianId"));
        ServiceBayEntity bay =
                serviceBayRepository
                        .findById(serviceBayId)
                        .orElseThrow(() -> validationError("Unknown serviceBayId"));

        if (!technician.getDealershipId().equals(dealershipId) || !bay.getDealershipId().equals(dealershipId)) {
            throw validationError("Technician or bay is not at the requested dealership");
        }

        if (!bayServiceTypeRepository.existsByServiceBayIdAndServiceTypeId(serviceBayId, serviceTypeId)) {
            throw validationError("Service bay does not support the service type");
        }

        Set<UUID> requiredSkills = loadRequiredSkillIds(serviceTypeId);
        Set<UUID> technicianSkills = loadTechnicianSkillIds(technicianId);
        boolean eligible =
                schedulingPolicy.isPairEligible(
                        dealershipId,
                        serviceTypeId,
                        technician.getDealershipId(),
                        technicianSkills,
                        requiredSkills,
                        bay.getDealershipId(),
                        Set.of(serviceTypeId));

        if (!eligible) {
            throw validationError("Technician and bay pair is not eligible for this service type");
        }

        return new TechnicianBayPair(technicianId, serviceBayId);
    }

    private TechnicianBayPair resolveAutoAssign(UUID dealershipId, UUID serviceTypeId, ServiceInterval interval) {
        Set<UUID> requiredSkills = loadRequiredSkillIds(serviceTypeId);
        Instant startAt = interval.start();
        Instant endAt = interval.end();

        List<TechnicianBayPair> eligibleFree = new ArrayList<>();
        List<TechnicianEntity> technicians = technicianRepository.findByDealershipIdOrderByIdAsc(dealershipId);
        List<ServiceBayEntity> bays = serviceBayRepository.findByDealershipIdOrderByIdAsc(dealershipId);

        for (TechnicianEntity technician : technicians) {
            Set<UUID> technicianSkills = loadTechnicianSkillIds(technician.getId());
            for (ServiceBayEntity bay : bays) {
                if (!bayServiceTypeRepository.existsByServiceBayIdAndServiceTypeId(bay.getId(), serviceTypeId)) {
                    continue;
                }
                boolean eligible =
                        schedulingPolicy.isPairEligible(
                                dealershipId,
                                serviceTypeId,
                                technician.getDealershipId(),
                                technicianSkills,
                                requiredSkills,
                                bay.getDealershipId(),
                                Set.of(serviceTypeId));
                if (!eligible) {
                    continue;
                }
                if (appointmentRepository.hasConfirmedTechnicianOverlap(
                                technician.getId(), startAt, endAt, null)
                        || appointmentRepository.hasConfirmedServiceBayOverlap(bay.getId(), startAt, endAt, null)) {
                    continue;
                }
                eligibleFree.add(new TechnicianBayPair(technician.getId(), bay.getId()));
            }
        }

        return schedulingPolicy
                .selectLowestEligiblePair(eligibleFree)
                .orElseThrow(
                        () -> new SchedulingProblemException(
                                HttpStatus.CONFLICT,
                                "RESOURCE_UNAVAILABLE",
                                "No technician and bay are available for the requested time"));
    }

    private Set<UUID> loadRequiredSkillIds(UUID serviceTypeId) {
        Set<UUID> ids = new HashSet<>();
        for (ServiceTypeSkillEntity link : serviceTypeSkillRepository.findByServiceTypeId(serviceTypeId)) {
            ids.add(link.getSkillId());
        }
        return ids;
    }

    private Set<UUID> loadTechnicianSkillIds(UUID technicianId) {
        Set<UUID> ids = new HashSet<>();
        for (TechnicianSkillEntity link : technicianSkillRepository.findByTechnicianId(technicianId)) {
            ids.add(link.getSkillId());
        }
        return ids;
    }

    private static SchedulingProblemException validationError(String detail) {
        return new SchedulingProblemException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail);
    }
}