package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.DealershipRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetDealershipService {

    private final DealershipRepository dealershipRepository;

    public GetDealershipService(DealershipRepository dealershipRepository) {
        this.dealershipRepository = dealershipRepository;
    }

    @Transactional(readOnly = true)
    public DealershipProfile get(UUID dealershipId) {
        return dealershipRepository
                .findById(dealershipId)
                .map(DealershipProfile::fromEntity)
                .orElseThrow(() -> SchedulingProblemException.notFound("Dealership not found"));
    }
}