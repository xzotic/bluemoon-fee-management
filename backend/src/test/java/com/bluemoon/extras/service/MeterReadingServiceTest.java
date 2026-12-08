package com.bluemoon.extras.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bluemoon.extras.dto.ExtrasDtos.MeterEntry;
import com.bluemoon.extras.dto.ExtrasDtos.MeterRow;
import com.bluemoon.extras.dto.ExtrasDtos.MeterSaveRequest;
import com.bluemoon.extras.dto.ExtrasDtos.UtilitySaveRequest;
import com.bluemoon.extras.dto.ExtrasDtos.UtilitySaveResult;
import com.bluemoon.extras.entity.MeterReading;
import com.bluemoon.extras.entity.UtilitySetting;
import com.bluemoon.extras.entity.UtilityTariff;
import com.bluemoon.extras.repository.MeterReadingRepository;
import com.bluemoon.extras.repository.UtilitySettingRepository;
import com.bluemoon.extras.repository.UtilityTariffRepository;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.HouseholdRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class MeterReadingServiceTest {

    private final MeterReadingRepository readingRepo = mock(MeterReadingRepository.class);
    private final UtilityTariffRepository tariffRepo = mock(UtilityTariffRepository.class);
    private final UtilitySettingRepository settingRepo = mock(UtilitySettingRepository.class);
    private final HouseholdRepository householdRepo = mock(HouseholdRepository.class);
    private final FeeCollectionRepository collectionRepo = mock(FeeCollectionRepository.class);
    private final ExtraFeeItemProvider feeItems = mock(ExtraFeeItemProvider.class);
    private final UtilityBillService billService = mock(UtilityBillService.class);
    private final MeterReadingService service = new MeterReadingService(
            readingRepo, tariffRepo, settingRepo, householdRepo, collectionRepo, feeItems, billService);

    private final Household h1 = household(1L, "P0501");
    private final Household h2 = household(2L, "P0502");
    private final List<MeterReading> savedReadings = new ArrayList<>();

    @BeforeEach
    void setUp() {
        // electricity price list, 5 tiers, VAT 8%
        UtilitySetting setting = new UtilitySetting();
        setting.setUtilityType("ELECTRICITY");
        setting.setUnit("kWh");
        setting.setVatPercent(new BigDecimal("8"));
        setting.setEnvFeePercent(BigDecimal.ZERO);
        when(settingRepo.findById("ELECTRICITY")).thenReturn(Optional.of(setting));
        when(tariffRepo.findByUtilityTypeOrderByTierNo("ELECTRICITY")).thenReturn(List.of(
                tier(1, "0", "100", "1901"), tier(2, "100", "200", "2289"), tier(3, "200", "400", "2894"),
                tier(4, "400", "700", "3456"), tier(5, "700", null, "3844")));

        when(householdRepo.search(any())).thenReturn(List.of(h1, h2));
        when(readingRepo.saveAll(any())).thenAnswer(inv -> {
            Iterable<MeterReading> in = inv.getArgument(0);
            in.forEach(savedReadings::add);
            return savedReadings;
        });
        when(billService.save(any(), any())).thenReturn(new UtilitySaveResult(8L, "Tiền điện tháng 12/2026", 1, 0, 0, List.of()));
    }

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

    private UtilityTariff tier(int no, String from, String to, String price) {
        UtilityTariff t = new UtilityTariff();
        t.setUtilityType("ELECTRICITY");
        t.setTierNo(no);
        t.setFromQty(new BigDecimal(from));
        t.setToQty(to == null ? null : new BigDecimal(to));
        t.setUnitPrice(new BigDecimal(price));
        return t;
    }

    private MeterReading reading(long householdId, String cycle, String previous, String current) {
        MeterReading r = new MeterReading();
        r.setHouseholdId(householdId);
        r.setUtilityType("ELECTRICITY");
        r.setBillingCycle(cycle);
        r.setPreviousIndex(new BigDecimal(previous));
        r.setCurrentIndex(new BigDecimal(current));
        r.setConsumption(new BigDecimal(current).subtract(new BigDecimal(previous)));
        r.setAmount(BigDecimal.ZERO);
        return r;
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

    private FeeItem fee() {
        FeeItem f = new FeeItem();
        f.setName("Tiền điện tháng 12/2026");
        ReflectionTestUtils.setField(f, "id", 8L);
        return f;
    }

    private MeterSaveRequest request(String type, MeterEntry... entries) {
        return new MeterSaveRequest(type, "2026-12", null, List.of(entries));
    }

    private MeterEntry entry(long householdId, String previous, String current) {
        return new MeterEntry(householdId, previous == null ? null : new BigDecimal(previous),
                current == null ? null : new BigDecimal(current));
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void billsTheConsumptionWithTiersAndVat() {
        service.save(request("ELECTRICITY", entry(1, "1000", "1300")), "admin");

        MeterReading saved = savedReadings.get(0);
        assertMoney("1000", saved.getPreviousIndex());
        assertMoney("1300", saved.getCurrentIndex());
        assertMoney("300", saved.getConsumption());
        assertMoney("765072", saved.getAmount()); // 708.400 + 8% VAT

        ArgumentCaptor<UtilitySaveRequest> sent = ArgumentCaptor.forClass(UtilitySaveRequest.class);
        verify(billService).save(sent.capture(), any());
        assertEquals("ELECTRICITY", sent.getValue().utilityType());
        assertEquals(1, sent.getValue().entries().size());
        assertMoney("765072", sent.getValue().entries().get(0).amount());
    }

    @Test
    void takesTheOldIndexFromLastMonthsReading() {
        when(readingRepo.findByUtilityTypeAndBillingCycleLessThanOrderByBillingCycleDesc("ELECTRICITY", "2026-12"))
                .thenReturn(List.of(reading(1, "2026-11", "1000", "1300")));

        service.save(request("ELECTRICITY", entry(1, null, "1400")), "admin");

        MeterReading saved = savedReadings.get(0);
        assertMoney("1300", saved.getPreviousIndex());
        assertMoney("100", saved.getConsumption());
        assertMoney("205308", saved.getAmount()); // 100 kWh x 1.901 = 190.100, plus 8% VAT
    }

    @Test
    void rejectsANewIndexLowerThanTheOldOne() {
        when(readingRepo.findByUtilityTypeAndBillingCycleLessThanOrderByBillingCycleDesc("ELECTRICITY", "2026-12"))
                .thenReturn(List.of(reading(1, "2026-11", "1000", "1300")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(request("ELECTRICITY", entry(1, null, "1200")), "admin"));

        assertEquals(400, ex.getStatusCode().value());
        assertTrue(savedReadings.isEmpty());
        verify(billService, never()).save(any(), any());
    }

    @Test
    void asksForTheStartingIndexOnAHouseholdsFirstReading() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(request("ELECTRICITY", entry(1, null, "500")), "admin"));

        assertEquals(400, ex.getStatusCode().value());
        verify(billService, never()).save(any(), any());
    }

    @Test
    void leavesAHouseholdThatAlreadyPaidUntouched() {
        FeeItem fee = fee();
        when(feeItems.find("ELECTRICITY", "2026-12")).thenReturn(fee);
        when(collectionRepo.search(8L, null, null, null)).thenReturn(List.of(collection(fee, h1, "500000", "500000")));

        UtilitySaveResult result = service.save(
                request("ELECTRICITY", entry(1, "0", "400"), entry(2, "0", "100")), "admin");

        assertEquals(1, savedReadings.size());
        assertEquals(2L, savedReadings.get(0).getHouseholdId());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("P0501")));

        ArgumentCaptor<UtilitySaveRequest> sent = ArgumentCaptor.forClass(UtilitySaveRequest.class);
        verify(billService).save(sent.capture(), any());
        assertEquals(1, sent.getValue().entries().size());
        assertEquals(2L, sent.getValue().entries().get(0).householdId());
    }

    @Test
    void removesTheUnpaidBillWhenConsumptionDropsToZero() {
        FeeItem fee = fee();
        FeeCollection unpaid = collection(fee, h1, "205308", "0");
        when(feeItems.find("ELECTRICITY", "2026-12")).thenReturn(fee);
        when(collectionRepo.search(8L, null, null, null)).thenReturn(List.of(unpaid));

        UtilitySaveResult result = service.save(request("ELECTRICITY", entry(1, "1300", "1300")), "admin");

        verify(collectionRepo).deleteAll(List.of(unpaid));
        verify(billService, never()).save(any(), any());
        assertEquals(0, result.created());
    }

    @Test
    void refusesInternetBecauseItHasNoMeter() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(request("INTERNET", entry(1, "0", "10")), "admin"));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void requiresAtLeastOneNewIndex() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(request("ELECTRICITY", entry(1, "0", null)), "admin"));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void sheetFillsTheOldIndexFromLastMonthAndMarksFirstReadingsEditable() {
        when(readingRepo.findByUtilityTypeAndBillingCycleLessThanOrderByBillingCycleDesc("ELECTRICITY", "2026-12"))
                .thenReturn(List.of(reading(1, "2026-11", "1000", "1300")));

        List<MeterRow> rows = service.list("ELECTRICITY", "2026-12");

        MeterRow first = rows.get(0);
        assertMoney("1300", first.previousIndex());
        assertFalse(first.previousEditable());
        assertNull(first.currentIndex());

        MeterRow second = rows.get(1);
        assertNull(second.previousIndex());
        assertTrue(second.previousEditable());
    }

    @Test
    void clearsReadingsOnlyForMeteredUtilities() {
        service.clearIfMetered("ELECTRICITY", "2026-12");
        service.clearIfMetered("INTERNET", "2026-12");

        verify(readingRepo).deleteByUtilityTypeAndBillingCycle("ELECTRICITY", "2026-12");
        verify(readingRepo, never()).deleteByUtilityTypeAndBillingCycle("INTERNET", "2026-12");
    }
}
