package com.bluemoon.extras.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bluemoon.extras.dto.ExtrasDtos.UtilityEntry;
import com.bluemoon.extras.dto.ExtrasDtos.UtilityRow;
import com.bluemoon.extras.dto.ExtrasDtos.UtilitySaveRequest;
import com.bluemoon.extras.dto.ExtrasDtos.UtilitySaveResult;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.HouseholdRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class UtilityBillServiceTest {

    private final HouseholdRepository householdRepo = mock(HouseholdRepository.class);
    private final FeeCollectionRepository collectionRepo = mock(FeeCollectionRepository.class);
    private final ExtraFeeItemProvider feeItems = mock(ExtraFeeItemProvider.class);
    private final UtilityBillService service = new UtilityBillService(householdRepo, collectionRepo, feeItems);

    private Household household(long id, String room) {
        Apartment a = new Apartment();
        a.setRoomCode(room);
        a.setFloorNumber(5);
        a.setAreaM2(new BigDecimal("75.00"));
        Household h = new Household();
        h.setApartment(a);
        h.setHeadOfHousehold("Head of " + room);
        ReflectionTestUtils.setField(h, "id", id);
        return h;
    }

    private FeeItem electricityFee() {
        FeeItem f = new FeeItem();
        f.setName("Tiền điện tháng 11/2026");
        ReflectionTestUtils.setField(f, "id", 8L);
        return f;
    }

    private FeeCollection collection(FeeItem fee, Household h, String due, String paid) {
        FeeCollection c = new FeeCollection();
        c.setFeeItem(fee);
        c.setHousehold(h);
        c.setAmountDue(new BigDecimal(due));
        c.setAmountPaid(new BigDecimal(paid));
        c.setStatus("UNPAID");
        return c;
    }

    private UtilitySaveRequest request(UtilityEntry... entries) {
        return new UtilitySaveRequest("ELECTRICITY", "2026-11", null, List.of(entries));
    }

    private List<FeeCollection> captureSaves() {
        List<FeeCollection> saved = new ArrayList<>();
        when(collectionRepo.saveAll(any())).thenAnswer(inv -> {
            Iterable<FeeCollection> in = inv.getArgument(0);
            in.forEach(saved::add);
            return saved;
        });
        return saved;
    }

    private void givenHouseholds(Household... hs) {
        when(householdRepo.search(null)).thenReturn(List.of(hs));
    }

    private void givenFeeItem(FeeItem fee) {
        when(feeItems.findOrCreate(any(), any(), any(), any(), any(), any(), any())).thenReturn(fee);
    }

    @Test
    void save_createsACollectionForEachLineWithAnAmount() {
        givenHouseholds(household(1L, "P0501"), household(2L, "P0502"));
        givenFeeItem(electricityFee());
        when(collectionRepo.search(any(), any(), any(), any())).thenReturn(new ArrayList<>());
        List<FeeCollection> saved = captureSaves();

        UtilitySaveResult r = service.save(request(
                new UtilityEntry(1L, new BigDecimal("520000")),
                new UtilityEntry(2L, null)), "admin");

        assertEquals(1, r.created());
        assertEquals(1, saved.size());
        assertEquals(0, new BigDecimal("520000").compareTo(saved.get(0).getAmountDue()));
        assertEquals("UNPAID", saved.get(0).getStatus());
    }

    @Test
    void save_updatesAnUnpaidAmount() {
        Household h1 = household(1L, "P0501");
        FeeItem fee = electricityFee();
        givenHouseholds(h1);
        givenFeeItem(fee);
        FeeCollection old = collection(fee, h1, "500000", "0");
        when(collectionRepo.search(any(), any(), any(), any())).thenReturn(new ArrayList<>(List.of(old)));
        captureSaves();

        UtilitySaveResult r = service.save(request(new UtilityEntry(1L, new BigDecimal("520000"))), "admin");

        assertEquals(1, r.updated());
        assertEquals(0, new BigDecimal("520000").compareTo(old.getAmountDue()));
    }

    @Test
    void save_warnsInsteadOfChangingAPaidAmount() {
        Household h1 = household(1L, "P0501");
        FeeItem fee = electricityFee();
        givenHouseholds(h1);
        givenFeeItem(fee);
        FeeCollection paid = collection(fee, h1, "500000", "500000");
        when(collectionRepo.search(any(), any(), any(), any())).thenReturn(new ArrayList<>(List.of(paid)));
        captureSaves();

        UtilitySaveResult r = service.save(request(new UtilityEntry(1L, new BigDecimal("520000"))), "admin");

        assertEquals(1, r.warnings().size());
        assertTrue(r.warnings().get(0).startsWith("P0501"));
        assertEquals(0, new BigDecimal("500000").compareTo(paid.getAmountDue()));
    }

    @Test
    void save_allBlankIs400() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.save(request(new UtilityEntry(1L, null), new UtilityEntry(2L, BigDecimal.ZERO)), "admin"));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void save_duplicateHouseholdIs400() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.save(request(
                        new UtilityEntry(1L, new BigDecimal("100000")),
                        new UtilityEntry(1L, new BigDecimal("200000"))), "admin"));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void save_unknownHouseholdIs404() {
        givenHouseholds(household(1L, "P0501"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.save(request(new UtilityEntry(99L, new BigDecimal("100000"))), "admin"));

        assertEquals(404, ex.getStatusCode().value());
    }

    @Test
    void save_unknownUtilityTypeIs400() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.save(new UtilitySaveRequest("GAS", "2026-11", null,
                        List.of(new UtilityEntry(1L, new BigDecimal("100000")))), "admin"));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void list_returnsEveryHouseholdEvenWithoutAFeeItemYet() {
        givenHouseholds(household(1L, "P0501"), household(2L, "P0502"));
        when(feeItems.find("ELECTRICITY", "2026-11")).thenReturn(null);

        List<UtilityRow> rows = service.list("electricity", "2026-11");

        assertEquals(2, rows.size());
        assertEquals(null, rows.get(0).amountDue());
    }
}
