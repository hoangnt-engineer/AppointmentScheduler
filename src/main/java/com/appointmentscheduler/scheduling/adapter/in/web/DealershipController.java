package com.appointmentscheduler.scheduling.adapter.in.web;

import com.appointmentscheduler.scheduling.adapter.in.web.dto.DealershipResponse;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.ServiceTypeListResponse;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.ServiceTypeSummary;
import com.appointmentscheduler.scheduling.application.GetDealershipService;
import com.appointmentscheduler.scheduling.application.ListDealershipServiceTypesService;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dealerships")
public class DealershipController {

    private final GetDealershipService getDealershipService;
    private final ListDealershipServiceTypesService listDealershipServiceTypesService;

    public DealershipController(
            GetDealershipService getDealershipService,
            ListDealershipServiceTypesService listDealershipServiceTypesService) {
        this.getDealershipService = getDealershipService;
        this.listDealershipServiceTypesService = listDealershipServiceTypesService;
    }

    @GetMapping("/{dealershipId}")
    DealershipResponse getDealership(@PathVariable UUID dealershipId) {
        return DealershipResponse.from(getDealershipService.get(dealershipId));
    }

    @GetMapping("/{dealershipId}/service-types")
    ServiceTypeListResponse listServiceTypes(@PathVariable UUID dealershipId) {
        return new ServiceTypeListResponse(
                listDealershipServiceTypesService.listForDealership(dealershipId).stream()
                        .map(ServiceTypeSummary::from)
                        .toList());
    }
}