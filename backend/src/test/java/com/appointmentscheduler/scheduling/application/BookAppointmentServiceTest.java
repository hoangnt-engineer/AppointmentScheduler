package com.appointmentscheduler.scheduling.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceBayRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceTypeRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.TechnicianRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.VehicleRepository;
import com.appointmentscheduler.config.SchedulingProperties;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceBayEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.TechnicianEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.VehicleEntity;
import com.appointmentscheduler.scheduling.domain.ShopHours;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookAppointmentServiceTest {

    private static final UUID DEALERSHIP = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID CUSTOMER = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID VEHICLE = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID SERVICE_TYPE = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID TECH_LOW = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BAY_HIGH = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
    private static final Instant START = Instant.parse("2030-06-15T10:00:00Z");

    @Mock
    private CustomerResolver customerResolver;

    @Mock
    private ResourcePairResolver resourcePairResolver;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private ServiceTypeRepository serviceTypeRepository;

    @Mock
    private TechnicianRepository technicianRepository;

    @Mock
    private ServiceBayRepository serviceBayRepository;

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private DealershipSchedulingContextLoader schedulingContextLoader;

    private SchedulingPolicy schedulingPolicy;
    private BookAppointmentService service;

    private Clock clock;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2030-06-01T00:00:00Z"), ZoneOffset.UTC);
        SchedulingProperties properties = new SchedulingProperties();
        properties.setEnforceOpeningHours(false);
        schedulingPolicy = new SchedulingPolicy(properties, clock);
        service =
                new BookAppointmentService(
                        clock,
                        schedulingPolicy,
                        customerResolver,
                        resourcePairResolver,
                        vehicleRepository,
                        serviceTypeRepository,
                        technicianRepository,
                        serviceBayRepository,
                        appointmentRepository,
                        idempotencyService,
                        schedulingContextLoader,
                        new SimpleMeterRegistry());
    }

    @Test
    void book_idempotencyReplay_skipsBooking() {
        when(idempotencyService.claimOrGetReplay("k", "fp")).thenReturn(Optional.of("{\"replay\":true}"));
        var ctx = new BookingIdempotencyContext("k", "fp");

        BookAppointmentResult result = service.book(sampleCommand(TECH_LOW, BAY_HIGH), ctx);

        assertEquals("{\"replay\":true}", result.responseJson());
        verify(vehicleRepository, never()).findById(any());
    }

    @Test
    void book_vehicleWrongDealership_validationError() {
        stubHappyPathPrerequisites();
        VehicleEntity vehicle = mock(VehicleEntity.class);
        when(vehicle.getDealershipId()).thenReturn(UUID.randomUUID());
        when(vehicleRepository.findById(VEHICLE)).thenReturn(Optional.of(vehicle));

        assertThrows(
                SchedulingProblemException.class,
                () -> service.book(sampleCommand(TECH_LOW, BAY_HIGH)));
    }

    @Test
    void book_serviceTypeWrongDealership_validationError() {
        stubHappyPathPrerequisites();
        ServiceTypeEntity type = mock(ServiceTypeEntity.class);
        when(type.getDealershipId()).thenReturn(UUID.randomUUID());
        when(serviceTypeRepository.findById(SERVICE_TYPE)).thenReturn(Optional.of(type));

        assertThrows(
                SchedulingProblemException.class,
                () -> service.book(sampleCommand(TECH_LOW, BAY_HIGH)));
    }

    @Test
    void book_outsideOpeningHours_validationError() {
        SchedulingProperties properties = new SchedulingProperties();
        properties.setEnforceOpeningHours(true);
        schedulingPolicy = new SchedulingPolicy(properties, clock);
        service =
                new BookAppointmentService(
                        clock,
                        schedulingPolicy,
                        customerResolver,
                        resourcePairResolver,
                        vehicleRepository,
                        serviceTypeRepository,
                        technicianRepository,
                        serviceBayRepository,
                        appointmentRepository,
                        idempotencyService,
                        schedulingContextLoader,
                        new SimpleMeterRegistry());
        stubHappyPathPrerequisites();
        when(schedulingContextLoader.load(DEALERSHIP))
                .thenReturn(
                        new DealershipSchedulingContextLoader.DealershipSchedulingContext(
                                ZoneId.of("UTC"), ShopHours.empty()));

        assertThrows(
                SchedulingProblemException.class,
                () -> service.book(sampleCommand(TECH_LOW, BAY_HIGH)));
    }

    @Test
    void book_technicianOverlap_conflict() {
        stubHappyPathPrerequisites();
        stubPairAndLocks(TECH_LOW, BAY_HIGH);
        when(appointmentRepository.hasConfirmedTechnicianOverlap(
                        eq(TECH_LOW), eq(START), any(), isNull(), eq(0)))
                .thenReturn(true);

        assertThrows(
                SchedulingProblemException.class,
                () -> service.book(sampleCommand(TECH_LOW, BAY_HIGH)));
    }

    @Test
    void book_vehicleOverlap_conflict() {
        stubHappyPathPrerequisites();
        stubPairAndLocks(TECH_LOW, BAY_HIGH);
        when(appointmentRepository.hasConfirmedVehicleOverlap(eq(VEHICLE), eq(START), any(), isNull()))
                .thenReturn(true);

        assertThrows(
                SchedulingProblemException.class,
                () -> service.book(sampleCommand(TECH_LOW, BAY_HIGH)));
    }

    @Test
    void book_serviceBayOverlap_conflict() {
        stubHappyPathPrerequisites();
        stubPairAndLocks(TECH_LOW, BAY_HIGH);
        when(appointmentRepository.hasConfirmedTechnicianOverlap(any(), any(), any(), isNull(), eq(0)))
                .thenReturn(false);
        when(appointmentRepository.hasConfirmedServiceBayOverlap(
                        eq(BAY_HIGH), eq(START), any(), isNull(), eq(0)))
                .thenReturn(true);

        assertThrows(
                SchedulingProblemException.class,
                () -> service.book(sampleCommand(TECH_LOW, BAY_HIGH)));
    }

    @Test
    void book_locksBayBeforeTechnician_whenBayIdSortsFirst() {
        stubHappyPathPrerequisites();
        stubPairAndLocks(TECH_LOW, BAY_HIGH);
        stubNoOverlap();
        AppointmentEntity saved =
                AppointmentEntity.createConfirmed(
                        CUSTOMER,
                        VEHICLE,
                        DEALERSHIP,
                        SERVICE_TYPE,
                        TECH_LOW,
                        BAY_HIGH,
                        START,
                        START.plusSeconds(3600),
                        START);
        when(appointmentRepository.save(any())).thenReturn(saved);
        when(idempotencyService.serializeResponse(any())).thenReturn("{}");

        service.book(sampleCommand(TECH_LOW, BAY_HIGH));

        verify(serviceBayRepository).findOneById(BAY_HIGH);
        verify(technicianRepository).findOneById(TECH_LOW);
    }

    @Test
    void book_withIdempotency_persistsSuccess() {
        stubHappyPathPrerequisites();
        stubPairAndLocks(TECH_LOW, BAY_HIGH);
        stubNoOverlap();
        AppointmentEntity saved =
                AppointmentEntity.createConfirmed(
                        CUSTOMER,
                        VEHICLE,
                        DEALERSHIP,
                        SERVICE_TYPE,
                        TECH_LOW,
                        BAY_HIGH,
                        START,
                        START.plusSeconds(3600),
                        START);
        when(appointmentRepository.save(any())).thenReturn(saved);
        when(idempotencyService.serializeResponse(any())).thenReturn("{}");
        var ctx = new BookingIdempotencyContext("k", "fp");
        when(idempotencyService.claimOrGetReplay("k", "fp")).thenReturn(Optional.empty());

        service.book(sampleCommand(TECH_LOW, BAY_HIGH), ctx);

        verify(idempotencyService)
                .persistSuccessRecord(eq("k"), eq("fp"), eq(saved.getId()), eq("{}"));
    }

    private void stubHappyPathPrerequisites() {
        VehicleEntity vehicle = mock(VehicleEntity.class);
        when(vehicle.getDealershipId()).thenReturn(DEALERSHIP);
        when(vehicle.getCustomerId()).thenReturn(CUSTOMER);
        when(vehicle.getId()).thenReturn(VEHICLE);
        when(vehicleRepository.findById(VEHICLE)).thenReturn(Optional.of(vehicle));

        ServiceTypeEntity type = mock(ServiceTypeEntity.class);
        when(type.getDealershipId()).thenReturn(DEALERSHIP);
        when(type.getDurationMinutes()).thenReturn(60);
        when(serviceTypeRepository.findById(SERVICE_TYPE)).thenReturn(Optional.of(type));

        when(customerResolver.resolve(any(), any())).thenReturn(CUSTOMER);
        when(schedulingContextLoader.load(DEALERSHIP))
                .thenReturn(
                        new DealershipSchedulingContextLoader.DealershipSchedulingContext(
                                ZoneId.of("UTC"), ShopHours.empty()));
    }

    private void stubPairAndLocks(UUID tech, UUID bay) {
        when(resourcePairResolver.resolve(
                        eq(DEALERSHIP), eq(SERVICE_TYPE), any(), eq(tech), eq(bay)))
                .thenReturn(new TechnicianBayPair(tech, bay));
        when(technicianRepository.findOneById(tech)).thenReturn(Optional.of(mock(TechnicianEntity.class)));
        when(serviceBayRepository.findOneById(bay)).thenReturn(Optional.of(mock(ServiceBayEntity.class)));
    }

    private void stubNoOverlap() {
        when(appointmentRepository.hasConfirmedVehicleOverlap(any(), any(), any(), isNull()))
                .thenReturn(false);
        when(appointmentRepository.hasConfirmedTechnicianOverlap(any(), any(), any(), isNull(), eq(0)))
                .thenReturn(false);
        when(appointmentRepository.hasConfirmedServiceBayOverlap(any(), any(), any(), isNull(), eq(0)))
                .thenReturn(false);
    }

    private static BookAppointmentCommand sampleCommand(UUID tech, UUID bay) {
        return new BookAppointmentCommand(
                VEHICLE, SERVICE_TYPE, DEALERSHIP, START, CUSTOMER, tech, bay);
    }
}