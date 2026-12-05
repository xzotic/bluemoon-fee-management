package com.bluemoon.resident.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.ApartmentRepository;
import com.bluemoon.resident.repository.HouseholdRepository;
import com.bluemoon.resident.repository.ResidentRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

class HouseholdServiceTest {

    private final HouseholdRepository householdRepo = mock(HouseholdRepository.class);
    private final ApartmentRepository apartmentRepo = mock(ApartmentRepository.class);
    private final ResidentRepository residentRepo = mock(ResidentRepository.class);
    private final HouseholdService service = new HouseholdService(householdRepo, apartmentRepo, residentRepo);

    private Household newHousehold() {
        Household h = new Household();
        h.setApartment(new Apartment());
        h.setHeadOfHousehold("Le Minh Cuong");
        return h;
    }

    @Test
    void cannotDeleteHouseholdThatStillHasResidents() {
        when(householdRepo.findByIdWithApartment(5L)).thenReturn(Optional.of(newHousehold()));
        when(residentRepo.existsByHouseholdId(5L)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.delete(5L));

        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    void deletingHouseholdWithFeeRecordsReturnsConflictInsteadOfServerError() {
        when(householdRepo.findByIdWithApartment(5L)).thenReturn(Optional.of(newHousehold()));
        doThrow(new DataIntegrityViolationException("fk_collection_household")).when(householdRepo).flush();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.delete(5L));

        assertEquals(409, ex.getStatusCode().value());
    }
}
