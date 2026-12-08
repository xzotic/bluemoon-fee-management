package com.bluemoon.extras.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bluemoon.auth.repository.UserRepository;
import com.bluemoon.extras.dto.ExtrasDtos.DeleteFeeResult;
import com.bluemoon.extras.repository.VehicleRepository;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.entity.FeePayment;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.fee.repository.FeeItemRepository;
import com.bluemoon.fee.repository.FeePaymentRepository;
import com.bluemoon.resident.repository.HouseholdRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** Deleting one month's fee item (parking, electricity, water, internet) with all its collections. */
class ExtraFeeRemovalTest {

    private final FeeItemRepository feeItemRepo = mock(FeeItemRepository.class);
    private final UserRepository userRepo = mock(UserRepository.class);
    private final FeeCollectionRepository collectionRepo = mock(FeeCollectionRepository.class);
    private final FeePaymentRepository paymentRepo = mock(FeePaymentRepository.class);
    private final ExtraFeeItemProvider provider =
            new ExtraFeeItemProvider(feeItemRepo, userRepo, collectionRepo, paymentRepo);

    private FeeItem waterFee() {
        FeeItem f = new FeeItem();
        f.setName("Tiền nước tháng 12/2026");
        f.setBillingCycle("2026-12");
        ReflectionTestUtils.setField(f, "id", 9L);
        return f;
    }

    private FeeCollection collection(FeeItem fee, String due, String paid) {
        FeeCollection c = new FeeCollection();
        c.setFeeItem(fee);
        c.setAmountDue(new BigDecimal(due));
        c.setAmountPaid(new BigDecimal(paid));
        c.setStatus("UNPAID");
        return c;
    }

    private FeeItem givenWaterFeeWith(FeeCollection... collections) {
        FeeItem fee = waterFee();
        when(feeItemRepo.search(null, "WATER", null)).thenReturn(List.of(fee));
        when(collectionRepo.search(9L, null, null, null)).thenReturn(List.of(collections));
        return fee;
    }

    @Test
    void deletesCollectionsAndFeeItemWhenNobodyHasPaid() {
        FeeItem fee = waterFee();
        List<FeeCollection> collections = List.of(collection(fee, "150000", "0"), collection(fee, "200000", "0"));
        when(feeItemRepo.search(null, "WATER", null)).thenReturn(List.of(fee));
        when(collectionRepo.search(9L, null, null, null)).thenReturn(collections);
        when(paymentRepo.history(null, 9L)).thenReturn(List.of());

        DeleteFeeResult result = provider.removeIfUnpaid("WATER", "2026-12");

        assertEquals(9L, result.feeItemId());
        assertEquals("Tiền nước tháng 12/2026", result.feeItemName());
        assertEquals(2, result.removedCollections());
        verify(collectionRepo).deleteAll(collections);
        verify(feeItemRepo).delete(fee);
    }

    @Test
    void refusesAndDeletesNothingWhenSomeHouseholdHasPaid() {
        FeeItem fee = waterFee();
        givenWaterFeeWith(collection(fee, "150000", "0"), collection(fee, "200000", "50000"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> provider.removeIfUnpaid("WATER", "2026-12"));

        assertEquals(409, ex.getStatusCode().value());
        verify(collectionRepo, never()).deleteAll(any());
        verify(feeItemRepo, never()).delete(any());
    }

    @Test
    void refusesWhenPaymentHistoryExistsEvenIfAmountsAreZero() {
        FeeItem fee = waterFee();
        givenWaterFeeWith(collection(fee, "150000", "0"));
        when(paymentRepo.history(null, 9L)).thenReturn(List.of(mock(FeePayment.class)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> provider.removeIfUnpaid("WATER", "2026-12"));

        assertEquals(409, ex.getStatusCode().value());
        verify(feeItemRepo, never()).delete(any());
    }

    @Test
    void returnsNotFoundWhenThereIsNoFeeItemForThatMonth() {
        when(feeItemRepo.search(null, "WATER", null)).thenReturn(List.of());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> provider.removeIfUnpaid("WATER", "2026-12"));

        assertEquals(404, ex.getStatusCode().value());
    }

    // ---- the two services only validate the input and hand over to the provider

    @Test
    void utilityServiceDeletesTheRequestedUtilityAndMonth() {
        ExtraFeeItemProvider feeItems = mock(ExtraFeeItemProvider.class);
        UtilityBillService service = new UtilityBillService(
                mock(HouseholdRepository.class), mock(FeeCollectionRepository.class), feeItems);
        DeleteFeeResult expected = new DeleteFeeResult(9L, "Tiền nước tháng 12/2026", 2);
        when(feeItems.removeIfUnpaid("WATER", "2026-12")).thenReturn(expected);

        assertEquals(expected, service.delete("water", "2026-12"));
    }

    @Test
    void utilityServiceRejectsAnUnknownUtilityBeforeTouchingData() {
        ExtraFeeItemProvider feeItems = mock(ExtraFeeItemProvider.class);
        UtilityBillService service = new UtilityBillService(
                mock(HouseholdRepository.class), mock(FeeCollectionRepository.class), feeItems);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.delete("GAS", "2026-12"));

        assertEquals(400, ex.getStatusCode().value());
        verify(feeItems, never()).removeIfUnpaid(any(), any());
    }

    @Test
    void parkingServiceDeletesTheParkingFeeOfThatMonth() {
        ExtraFeeItemProvider feeItems = mock(ExtraFeeItemProvider.class);
        ParkingFeeService service = new ParkingFeeService(
                mock(VehicleRepository.class), mock(FeeCollectionRepository.class), feeItems);
        DeleteFeeResult expected = new DeleteFeeResult(7L, "Phí gửi xe tháng 12/2026", 2);
        when(feeItems.removeIfUnpaid("PARKING", "2026-12")).thenReturn(expected);

        assertEquals(expected, service.delete("2026-12"));
    }

    @Test
    void parkingServiceRejectsABadMonthFormat() {
        ExtraFeeItemProvider feeItems = mock(ExtraFeeItemProvider.class);
        ParkingFeeService service = new ParkingFeeService(
                mock(VehicleRepository.class), mock(FeeCollectionRepository.class), feeItems);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.delete("12/2026"));

        assertEquals(400, ex.getStatusCode().value());
        verify(feeItems, never()).removeIfUnpaid(any(), any());
    }
}
