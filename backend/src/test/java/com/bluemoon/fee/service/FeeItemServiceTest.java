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
}
