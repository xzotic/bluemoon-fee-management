package com.bluemoon.extras.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bluemoon.extras.dto.ExtrasDtos.VehicleRequest;
import com.bluemoon.extras.dto.ExtrasDtos.VehicleResponse;
import com.bluemoon.extras.entity.Vehicle;
import com.bluemoon.extras.repository.VehicleRepository;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.HouseholdRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class VehicleServiceTest {

    private final VehicleRepository vehicleRepo = mock(VehicleRepository.class);
    private final HouseholdRepository householdRepo = mock(HouseholdRepository.class);
    private final VehicleService service = new VehicleService(vehicleRepo, householdRepo);

    private Household household(long id) {
        Apartment a = new Apartment();
        a.setRoomCode("P0501");
        a.setFloorNumber(5);
        a.setAreaM2(new BigDecimal("75.00"));
        Household h = new Household();
        h.setApartment(a);
        h.setHeadOfHousehold("Le Minh Cuong");
        ReflectionTestUtils.setField(h, "id", id);
        return h;
    }

    @Test
    void create_normalizesPlateAndReturnsMonthlyFee() {
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(household(1L)));
        when(vehicleRepo.existsByLicensePlate("30K-111.22")).thenReturn(false);
        when(vehicleRepo.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse r = service.create(new VehicleRequest(1L, " car ", "  30k-111.22 "));

        assertEquals("CAR", r.vehicleType());
        assertEquals("30K-111.22", r.licensePlate());
        assertEquals(0, new BigDecimal("1200000").compareTo(r.monthlyFee()));
        assertEquals("P0501", r.roomCode());
    }

    @Test
    void create_motorbikeFeeIs70000() {
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(household(1L)));
        when(vehicleRepo.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse r = service.create(new VehicleRequest(1L, "MOTORBIKE", "29A1-123.45"));

        assertEquals(0, new BigDecimal("70000").compareTo(r.monthlyFee()));
    }

    @Test
    void create_duplicatePlateIs409() {
        when(vehicleRepo.existsByLicensePlate("29A1-123.45")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.create(new VehicleRequest(1L, "MOTORBIKE", "29a1-123.45")));

        assertEquals(409, ex.getStatusCode().value());
        verify(vehicleRepo, never()).save(any(Vehicle.class));
    }

    @Test
    void create_unknownTypeIs400() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.create(new VehicleRequest(1L, "BICYCLE", "29A1-123.45")));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void create_unknownHouseholdIs404() {
        when(householdRepo.findByIdWithApartment(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.create(new VehicleRequest(99L, "CAR", "30K-111.22")));

        assertEquals(404, ex.getStatusCode().value());
    }

    @Test
    void update_samePlateOnSameVehicleIsAllowed() {
        Vehicle v = new Vehicle();
        v.setHousehold(household(1L));
        v.setVehicleType("MOTORBIKE");
        v.setLicensePlate("29A1-123.45");
        ReflectionTestUtils.setField(v, "id", 7L);
        when(vehicleRepo.findByIdWithDetails(7L)).thenReturn(Optional.of(v));
        when(vehicleRepo.existsByLicensePlateAndIdNot("29A1-123.45", 7L)).thenReturn(false);
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(household(1L)));
        when(vehicleRepo.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse r = service.update(7L, new VehicleRequest(1L, "CAR", "29A1-123.45"));

        assertEquals("CAR", r.vehicleType());
    }
}
