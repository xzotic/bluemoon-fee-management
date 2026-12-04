package com.bluemoon.resident.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bluemoon.resident.dto.ResidentDtos.ResidencyChangeRequest;
import com.bluemoon.resident.dto.ResidentDtos.ResidencyChangeResponse;
import com.bluemoon.resident.dto.ResidentDtos.ResidentRequest;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.entity.ResidencyChange;
import com.bluemoon.resident.entity.Resident;
import com.bluemoon.resident.repository.HouseholdRepository;
import com.bluemoon.resident.repository.ResidencyChangeRepository;
import com.bluemoon.resident.repository.ResidentRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ResidentServiceTest {

    private final ResidentRepository residentRepo = mock(ResidentRepository.class);
    private final HouseholdRepository householdRepo = mock(HouseholdRepository.class);
    private final ResidencyChangeRepository changeRepo = mock(ResidencyChangeRepository.class);
    private final ResidentService service = new ResidentService(residentRepo, householdRepo, changeRepo);

    private Resident newResident() {
        Apartment a = new Apartment();
        a.setRoomCode("P0501");
        a.setFloorNumber(5);
        a.setAreaM2(new BigDecimal("75.00"));
        Household h = new Household();
        h.setApartment(a);
        h.setHeadOfHousehold("Le Minh Cuong");
        Resident r = new Resident();
        r.setHousehold(h);
        r.setFullName("Nguyen Thi Hoa");
        r.setResidencyStatus("THUONG_TRU");
        return r;
    }

    private void stubResident(Resident r) {
        when(residentRepo.findByIdWithDetails(1L)).thenReturn(Optional.of(r));
        when(changeRepo.save(any(ResidencyChange.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void temporaryAbsenceUpdatesStatusAndStoresDatesAndAuthor() {
        Resident r = newResident();
        stubResident(r);

        ResidencyChangeResponse res = service.recordChange(1L,
                new ResidencyChangeRequest("tam_vang", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), "Ve que"),
                "admin");

        assertEquals("TAM_VANG", r.getResidencyStatus());
        assertEquals("TAM_VANG", res.changeType());
        assertEquals(LocalDate.of(2026, 12, 1), res.fromDate());
        assertEquals(LocalDate.of(2026, 12, 15), res.toDate());
        assertEquals("admin", res.recordedBy());
    }

    @Test
    void movingOutMarksResidentAsMovedAway() {
        Resident r = newResident();
        stubResident(r);

        service.recordChange(1L, new ResidencyChangeRequest("CHUYEN_DI", LocalDate.of(2026, 12, 1), null, null), "admin");

        assertEquals("DA_CHUYEN_DI", r.getResidencyStatus());
    }

    @Test
    void returningRestoresPermanentResidence() {
        Resident r = newResident();
        r.setResidencyStatus("TAM_VANG");
        stubResident(r);

        service.recordChange(1L, new ResidencyChangeRequest("TRO_VE", LocalDate.of(2026, 12, 16), null, null), "admin");

        assertEquals("THUONG_TRU", r.getResidencyStatus());
    }

    @Test
    void endDateBeforeStartDateIsRejected() {
        stubResident(newResident());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.recordChange(1L,
                        new ResidencyChangeRequest("TAM_VANG", LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 1), null),
                        "admin"));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void unknownChangeTypeIsRejected() {
        stubResident(newResident());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.recordChange(1L,
                        new ResidencyChangeRequest("FLY_AWAY", LocalDate.of(2026, 12, 1), null, null),
                        "admin"));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void duplicateIdNumberIsRejectedOnCreate() {
        when(residentRepo.countByIdNumberExcluding("001090000001", null)).thenReturn(1L);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(new ResidentRequest(1L, "Someone", "001090000001", null, "THUONG_TRU", null)));

        assertEquals(409, ex.getStatusCode().value());
    }
}
