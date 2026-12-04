package com.bluemoon.resident.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bluemoon.resident.dto.ResidentDtos.ApartmentRequest;
import com.bluemoon.resident.dto.ResidentDtos.ApartmentResponse;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.repository.ApartmentRepository;
import com.bluemoon.resident.repository.HouseholdRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ApartmentServiceTest {

    private final ApartmentRepository apartmentRepo = mock(ApartmentRepository.class);
    private final HouseholdRepository householdRepo = mock(HouseholdRepository.class);
    private final ApartmentService service = new ApartmentService(apartmentRepo, householdRepo);

    @Test
    void misspelledTypeIsRejected() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(new ApartmentRequest("PH01", 30, new BigDecimal("120"), "PENHOUSE", null)));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void penthouseTypeIsAcceptedAndNormalised() {
        when(apartmentRepo.save(any(Apartment.class))).thenAnswer(inv -> inv.getArgument(0));

        ApartmentResponse res = service.create(new ApartmentRequest("PH01", 30, new BigDecimal("120"), "penthouse", null));

        assertEquals("PENTHOUSE", res.apartmentType());
    }

    @Test
    void duplicateRoomCodeIsRejected() {
        when(apartmentRepo.existsByRoomCode("P0501")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(new ApartmentRequest("P0501", 5, new BigDecimal("75"), "RESIDENTIAL", null)));

        assertEquals(409, ex.getStatusCode().value());
    }
}
