package com.bluemoon.fee.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bluemoon.fee.dto.FeeDtos.FeeItemRequest;
import com.bluemoon.fee.dto.FeeDtos.FeeItemResponse;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.fee.repository.FeeItemRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class FeeItemServiceTest {

    private final FeeItemRepository itemRepo = mock(FeeItemRepository.class);
    private final FeeCollectionRepository collectionRepo = mock(FeeCollectionRepository.class);
    private final UserDirectory users = mock(UserDirectory.class);
    private final FeeItemService service = new FeeItemService(itemRepo, collectionRepo, users);

    private FeeItemRequest request(String name, String category, String billingType, String price) {
        return new FeeItemRequest(name, category, billingType, new BigDecimal(price), "2026-12", null, null);
    }

    private FeeItem existingServiceFee(String price) {
        FeeItem f = new FeeItem();
        f.setName("Old name");
        f.setCategory("SERVICE");
        f.setBillingType("MANDATORY_AREA");
        f.setUnitPrice(new BigDecimal(price));
        return f;
    }

    private int statusOf(ResponseStatusException ex) {
        return ex.getStatusCode().value();
    }

    @Test
    void serviceFeeBelowMinimumIsRejected() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(request("Service", "SERVICE", "MANDATORY_AREA", "2000"), "admin"));
        assertEquals(400, statusOf(ex));
    }

    @Test
    void serviceFeeAboveMaximumIsRejected() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(request("Service", "SERVICE", "MANDATORY_AREA", "17000"), "admin"));
        assertEquals(400, statusOf(ex));
    }

    @Test
    void managementFeeBelowMinimumIsRejected() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(request("Management", "MANAGEMENT", "MANDATORY_AREA", "6999"), "admin"));
        assertEquals(400, statusOf(ex));
    }

    @Test
    void managementFeeAtMinimumIsAccepted() {
        when(itemRepo.save(any(FeeItem.class))).thenAnswer(inv -> inv.getArgument(0));

        FeeItemResponse res = service.create(request("Management", "management", "mandatory_area", "7000"), "admin");

        assertEquals("MANAGEMENT", res.category());
        assertEquals("MANDATORY_AREA", res.billingType());
        assertEquals(0, new BigDecimal("7000").compareTo(res.unitPrice()));
        assertEquals(0L, res.collectionCount());
    }

    @Test
    void contributionMustBeVoluntary() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(request("Fund", "CONTRIBUTION", "MANDATORY_AREA", "0"), "admin"));
        assertEquals(400, statusOf(ex));
    }

    @Test
    void serviceFeeCannotBeVoluntary() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(request("Service", "SERVICE", "VOLUNTARY", "10000"), "admin"));
        assertEquals(400, statusOf(ex));
    }

    @Test
    void unknownCategoryIsRejected() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(request("Parking", "PARKING", "MANDATORY_AREA", "10000"), "admin"));
        assertEquals(400, statusOf(ex));
    }

    @Test
    void feeItemWithCollectionsCannotBeDeleted() {
        when(itemRepo.findById(1L)).thenReturn(Optional.of(existingServiceFee("10000")));
        when(collectionRepo.existsByFeeItemId(1L)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.delete(1L));

        assertEquals(409, statusOf(ex));
    }

    @Test
    void priceCannotChangeOnceCollectionsExist() {
        when(itemRepo.findById(1L)).thenReturn(Optional.of(existingServiceFee("10000")));
        when(collectionRepo.countByFeeItemId(1L)).thenReturn(3L);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.update(1L, request("Old name", "SERVICE", "MANDATORY_AREA", "12000")));

        assertEquals(409, statusOf(ex));
    }

    @Test
    void nameCanStillChangeOnceCollectionsExist() {
        when(itemRepo.findById(1L)).thenReturn(Optional.of(existingServiceFee("10000")));
        when(collectionRepo.countByFeeItemId(1L)).thenReturn(3L);
        when(itemRepo.save(any(FeeItem.class))).thenAnswer(inv -> inv.getArgument(0));

        FeeItemResponse res = service.update(1L, request("New name", "SERVICE", "MANDATORY_AREA", "10000"));

        assertEquals("New name", res.name());
        assertEquals(3L, res.collectionCount());
    }

    @Test
    void missingFeeItemReturnsNotFound() {
        when(itemRepo.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.get(99L));

        assertEquals(404, statusOf(ex));
    }

    private FeeItemRequest withCycle(String category, String price, String cycle) {
        String type = category.equals("CONTRIBUTION") ? "VOLUNTARY" : "MANDATORY_AREA";
        return new FeeItemRequest("Fee", category, type, new BigDecimal(price), cycle, null, null);
    }

    @Test
    void secondServiceFeeForTheSameMonthIsRejected() {
        when(itemRepo.existsForCycle("SERVICE", "2026-12", null)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(withCycle("SERVICE", "8000", "2026-12"), "admin"));
        assertEquals(409, statusOf(ex));
    }

    @Test
    void editingAFeeDoesNotCountItselfAsADuplicate() {
        FeeItem existing = existingServiceFee("8000");
        existing.setBillingCycle("2026-12");
        when(itemRepo.findById(7L)).thenReturn(Optional.of(existing));
        when(itemRepo.existsForCycle("SERVICE", "2026-12", 7L)).thenReturn(false);
        when(itemRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertEquals("2026-12", service.update(7L, withCycle("SERVICE", "8000", "2026-12")).billingCycle());
    }

    @Test
    void monthlyFeeNeedsItsBillingMonth() {
        assertEquals(400, statusOf(assertThrows(ResponseStatusException.class, () ->
                service.create(withCycle("MANAGEMENT", "7000", null), "admin"))));
        assertEquals(400, statusOf(assertThrows(ResponseStatusException.class, () ->
                service.create(withCycle("MANAGEMENT", "7000", "Tháng 12"), "admin"))));
        assertEquals(400, statusOf(assertThrows(ResponseStatusException.class, () ->
                service.create(withCycle("MANAGEMENT", "7000", "2026-13"), "admin"))));
    }

    @Test
    void contributionRoundMayNameAQuarterOrHaveNoCycle() {
        when(itemRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertEquals("2026-Q4", service.create(withCycle("CONTRIBUTION", "0", "2026-q4"), "admin").billingCycle());
        assertEquals(null, service.create(withCycle("CONTRIBUTION", "0", ""), "admin").billingCycle());
        assertEquals(400, statusOf(assertThrows(ResponseStatusException.class, () ->
                service.create(withCycle("CONTRIBUTION", "0", "đợt 2"), "admin"))));
    }
}
