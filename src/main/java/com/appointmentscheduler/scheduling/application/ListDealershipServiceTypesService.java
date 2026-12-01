package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.DealershipRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceTypeRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListDealershipServiceTypesService {

    private final DealershipRepository dealershipRepository;
    private final ServiceTypeRepository serviceTypeRepository;

    public ListDealershipServiceTypesService(
            DealershipRepository dealershipRepository, ServiceTypeRepository serviceTypeRepository) {
        this.dealershipRepository = dealershipRepository;
        this.serviceTypeRepository = serviceTypeRepository;
    }

    @Transactional(readOnly = true)
    public List<ServiceTypeCatalogItem> listForDealership(UUID dealershipId) {
        if (!dealershipRepository.existsById(dealershipId)) {
            throw SchedulingProblemException.notFound("Dealership not found");
        }
        return serviceTypeRepository.findByDealershipId(dealershipId).stream()
                .map(ServiceTypeCatalogItem::fromEntity)
                .toList();
    }
}