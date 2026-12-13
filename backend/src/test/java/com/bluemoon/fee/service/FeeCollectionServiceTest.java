package com.bluemoon.fee.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bluemoon.fee.dto.FeeDtos.CollectionCreateRequest;
import com.bluemoon.fee.dto.FeeDtos.CollectionResponse;
import com.bluemoon.fee.dto.FeeDtos.GenerateResult;
import com.bluemoon.fee.dto.FeeDtos.HouseholdNotice;
import com.bluemoon.fee.dto.FeeDtos.PaymentRequest;
import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.entity.FeePayment;
import com.bluemoon.fee.repository.FeeCollectionRepository;
import com.bluemoon.fee.repository.FeeItemRepository;
import com.bluemoon.fee.repository.FeePaymentRepository;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.resident.repository.HouseholdRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class FeeCollectionServiceTest {

    private final FeeCollectionRepository collectionRepo = mock(FeeCollectionRepository.class);
    private final FeePaymentRepository paymentRepo = mock(FeePaymentRepository.class);
    private final FeeItemRepository itemRepo = mock(FeeItemRepository.class);
    private final HouseholdRepository householdRepo = mock(HouseholdRepository.class);
    private final UserDirectory users = mock(UserDirectory.class);
    private final FeeCollectionService service =
            new FeeCollectionService(collectionRepo, paymentRepo, itemRepo, householdRepo, users);

    private Household household(long id, String room, String area) {
        Apartment a = new Apartment();
        a.setRoomCode(room);
        a.setFloorNumber(5);
        a.setAreaM2(new BigDecimal(area));
        Household h = new Household();
        h.setApartment(a);
        h.setHeadOfHousehold("Head of " + room);
        ReflectionTestUtils.setField(h, "id", id);
        return h;
    }

    private FeeItem fee(String billingType, String price) {
        FeeItem f = new FeeItem();
        f.setName("Test fee");
        f.setCategory(billingType.equals("VOLUNTARY") ? "CONTRIBUTION" : "SERVICE");
        f.setBillingType(billingType);
        f.setUnitPrice(new BigDecimal(price));
        ReflectionTestUtils.setField(f, "id", 1L);
        return f;
    }

    private FeeCollection collection(FeeItem fee, Household household, String due, String paid) {
        FeeCollection c = new FeeCollection();
        c.setFeeItem(fee);
        c.setHousehold(household);
        c.setAmountDue(new BigDecimal(due));
        c.setAmountPaid(new BigDecimal(paid));
        c.setStatus("UNPAID");
        ReflectionTestUtils.setField(c, "id", 5L);
        return c;
    }

    private boolean same(String expected, BigDecimal actual) {
        return new BigDecimal(expected).compareTo(actual) == 0;
    }

    private int statusOf(ResponseStatusException ex) {
        return ex.getStatusCode().value();
    }

    // ---------- tạo cho mọi hộ ----------

    @Test
    void generateCreatesAreaTimesPriceForEveryHousehold() {
        Household h1 = household(1L, "P0501", "75.00");
        Household h2 = household(2L, "P0502", "85.50");
        when(itemRepo.findById(1L)).thenReturn(Optional.of(fee("MANDATORY_AREA", "10000")));
        when(householdRepo.search(null)).thenReturn(List.of(h1, h2));
        when(collectionRepo.findHouseholdIdsByFeeItemId(1L)).thenReturn(List.of());
        List<FeeCollection> saved = new ArrayList<>();
        when(collectionRepo.saveAll(any())).thenAnswer(inv -> {
            Iterable<FeeCollection> in = inv.getArgument(0);
            in.forEach(saved::add);
            return saved;
        });

        GenerateResult result = service.generate(1L);

        assertEquals(2, result.created());
        assertEquals(0, result.skippedExisting());
        assertEquals(2, result.totalHouseholds());
        assertEquals(true, same("750000", saved.get(0).getAmountDue()));
        assertEquals(true, same("855000", saved.get(1).getAmountDue()));
        assertEquals("UNPAID", saved.get(0).getStatus());
    }

    @Test
    void generateSkipsHouseholdsThatAlreadyHaveTheFee() {
        Household h1 = household(1L, "P0501", "75.00");
        Household h2 = household(2L, "P0502", "85.50");
        when(itemRepo.findById(1L)).thenReturn(Optional.of(fee("MANDATORY_AREA", "10000")));
        when(householdRepo.search(null)).thenReturn(List.of(h1, h2));
        when(collectionRepo.findHouseholdIdsByFeeItemId(1L)).thenReturn(List.of(1L));
        List<FeeCollection> saved = new ArrayList<>();
        when(collectionRepo.saveAll(any())).thenAnswer(inv -> {
            Iterable<FeeCollection> in = inv.getArgument(0);
            in.forEach(saved::add);
            return saved;
        });

        GenerateResult result = service.generate(1L);

        assertEquals(1, result.created());
        assertEquals(1, result.skippedExisting());
        assertSame(h2, saved.get(0).getHousehold());
    }

    @Test
    void generateIsRejectedForVoluntaryFees() {
        when(itemRepo.findById(1L)).thenReturn(Optional.of(fee("VOLUNTARY", "0")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.generate(1L));

        assertEquals(400, statusOf(ex));
    }

    // ---------- gán cho một hộ ----------

    @Test
    void mandatoryFeeAmountIsAlwaysComputedFromArea() {
        when(itemRepo.findById(1L)).thenReturn(Optional.of(fee("MANDATORY_AREA", "10000")));
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(household(1L, "P0501", "75.00")));
        when(collectionRepo.save(any(FeeCollection.class))).thenAnswer(inv -> inv.getArgument(0));

        CollectionResponse res = service.create(
                new CollectionCreateRequest(1L, 1L, new BigDecimal("1"), false), "admin");

        assertEquals(true, same("750000", res.amountDue()));
        assertEquals("UNPAID", res.status());
    }

    @Test
    void duplicateCollectionIsRejected() {
        when(itemRepo.findById(1L)).thenReturn(Optional.of(fee("MANDATORY_AREA", "10000")));
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(household(1L, "P0501", "75.00")));
        when(collectionRepo.existsByFeeItemIdAndHouseholdId(1L, 1L)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(new CollectionCreateRequest(1L, 1L, null, false), "admin"));

        assertEquals(409, statusOf(ex));
    }

    @Test
    void parkingFeeCannotBeAssignedByHand() {
        FeeItem parking = fee("VOLUNTARY", "0");
        parking.setCategory("PARKING");
        when(itemRepo.findById(1L)).thenReturn(Optional.of(parking));
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(household(1, "P0501", "75")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.create(new CollectionCreateRequest(1L, 1L, new BigDecimal("500000"), false), "admin"));
        assertEquals(400, ex.getStatusCode().value());
        verify(collectionRepo, times(0)).save(any());
    }

    @Test
    void voluntaryContributionWithoutAmountIsRejected() {
        when(itemRepo.findById(1L)).thenReturn(Optional.of(fee("VOLUNTARY", "0")));
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(household(1L, "P0501", "75.00")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.create(new CollectionCreateRequest(1L, 1L, null, false), "admin"));

        assertEquals(400, statusOf(ex));
    }

    @Test
    void voluntaryContributionPaidImmediatelyIsMarkedPaid() {
        when(itemRepo.findById(1L)).thenReturn(Optional.of(fee("VOLUNTARY", "0")));
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(household(1L, "P0501", "75.00")));
        when(collectionRepo.save(any(FeeCollection.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepo.save(any(FeePayment.class))).thenAnswer(inv -> inv.getArgument(0));

        CollectionResponse res = service.create(
                new CollectionCreateRequest(1L, 1L, new BigDecimal("200000"), true), "admin");

        assertEquals("PAID", res.status());
        assertEquals(true, same("200000", res.amountPaid()));
        assertEquals(true, same("0", res.amountRemaining()));
    }

    // ---------- nộp tiền ----------

    @Test
    void paymentLargerThanRemainingBalanceIsRejected() {
        FeeCollection c = collection(fee("MANDATORY_AREA", "10000"), household(1L, "P0501", "75.00"), "1000", "400");
        when(collectionRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(c));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.pay(5L, new PaymentRequest(new BigDecimal("700"), null), "admin"));

        assertEquals(400, statusOf(ex));
    }

    @Test
    void partialThenFullPaymentMovesStatusFromPartialToPaid() {
        FeeCollection c = collection(fee("MANDATORY_AREA", "10000"), household(1L, "P0501", "75.00"), "1000", "0");
        when(collectionRepo.findByIdForUpdate(5L)).thenReturn(Optional.of(c));
        when(collectionRepo.save(any(FeeCollection.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepo.save(any(FeePayment.class))).thenAnswer(inv -> inv.getArgument(0));

        CollectionResponse first = service.pay(5L, new PaymentRequest(new BigDecimal("400"), "first"), "admin");
        assertEquals("PARTIAL", first.status());
        assertEquals(true, same("600", first.amountRemaining()));

        CollectionResponse second = service.pay(5L, new PaymentRequest(new BigDecimal("600"), null), "admin");
        assertEquals("PAID", second.status());
        assertEquals(true, same("0", second.amountRemaining()));

        // mỗi lần nộp lưu thành một dòng lịch sử
        verify(paymentRepo, times(2)).save(any(FeePayment.class));
    }

    @Test
    void payingUnknownCollectionReturnsNotFound() {
        when(collectionRepo.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                service.pay(99L, new PaymentRequest(new BigDecimal("100"), null), "admin"));

        assertEquals(404, statusOf(ex));
    }

    // ---------- xóa ----------

    @Test
    void collectionWithPaymentsCannotBeDeleted() {
        FeeCollection c = collection(fee("MANDATORY_AREA", "10000"), household(1L, "P0501", "75.00"), "1000", "100");
        when(collectionRepo.findByIdWithDetails(5L)).thenReturn(Optional.of(c));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.delete(5L));

        assertEquals(409, statusOf(ex));
    }

    // ---------- thông báo thu phí ----------

    @Test
    void noticeWithoutCycleListsOnlyOutstandingFees() {
        Household h = household(1L, "P0501", "75.00");
        FeeItem f = fee("MANDATORY_AREA", "10000");
        when(householdRepo.findByIdWithApartment(1L)).thenReturn(Optional.of(h));
        when(collectionRepo.search(null, 1L, null, null)).thenReturn(List.of(
                collection(f, h, "1000", "1000"),
                collection(f, h, "500", "0")));

        HouseholdNotice notice = service.notice(1L, null);

        assertEquals(1, notice.lines().size());
        assertEquals(true, same("500", notice.totalRemaining()));
        assertEquals("P0501", notice.roomCode());
    }
}
