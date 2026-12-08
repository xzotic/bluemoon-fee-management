package com.bluemoon.statistics.service;

import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.entity.FeePayment;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.statistics.dto.StatisticsDtos.*;
import com.bluemoon.statistics.repository.StatisticsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StatisticsServiceTest {

    private final StatisticsRepository repo = mock(StatisticsRepository.class);
    private final StatisticsService service = new StatisticsService(repo);

    private static final StatisticsFilter EMPTY_FILTER =
            new StatisticsFilter(null, null, null, null, null, null, null, null, DateMode.BILLING_PERIOD);

    private Household household(long id, String roomCode, String headName, String area) {
        Apartment a = new Apartment();
        a.setRoomCode(roomCode);
        a.setFloorNumber(5);
        a.setAreaM2(new BigDecimal(area));
        ReflectionTestUtils.setField(a, "id", id);

        Household h = new Household();
        h.setApartment(a);
        h.setHeadOfHousehold(headName);
        h.setPhone("090000000" + id);
        ReflectionTestUtils.setField(h, "id", id);
        return h;
    }

    private FeeItem feeItem(long id, String name, String category, String billingType, String cycle, LocalDate dueDate) {
        FeeItem f = new FeeItem();
        f.setName(name);
        f.setCategory(category);
        f.setBillingType(billingType);
        f.setUnitPrice(BigDecimal.ZERO);
        f.setBillingCycle(cycle);
        f.setDueDate(dueDate);
        ReflectionTestUtils.setField(f, "id", id);
        ReflectionTestUtils.setField(f, "createdAt", LocalDateTime.of(2026, 11, 1, 8, 0));
        return f;
    }

    private FeeCollection collection(long id, FeeItem fee, Household household, String due, String paid, String status, LocalDateTime paidAt) {
        FeeCollection c = new FeeCollection();
        c.setFeeItem(fee);
        c.setHousehold(household);
        c.setAmountDue(new BigDecimal(due));
        c.setAmountPaid(new BigDecimal(paid));
        c.setStatus(status);
        c.setPaidAt(paidAt);
        ReflectionTestUtils.setField(c, "id", id);
        return c;
    }

    private FeePayment payment(long id, FeeCollection c, String amount, LocalDateTime paidAt, String note) {
        FeePayment p = new FeePayment();
        p.setCollection(c);
        p.setAmount(new BigDecimal(amount));
        p.setPaidAt(paidAt);
        p.setNote(note);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but was " + actual);
    }

    @Test
    void emptyDatabaseReturnsZerosWithoutDivisionByZero() {
        when(repo.findAllFeeItems()).thenReturn(List.of());
        when(repo.findAllCollectionsWithDetails()).thenReturn(List.of());
        when(repo.findAllPaymentsWithDetails()).thenReturn(List.of());

        OverviewResponse overview = service.getOverview(EMPTY_FILTER);

        assertAmount("0", overview.totalDue());
        assertAmount("0", overview.totalCollected());
        assertAmount("0", overview.totalRemaining());
        assertEquals(0.0, overview.collectionRate());
        assertEquals(0L, overview.totalHouseholds());
        assertEquals(0.0, overview.householdCompletionRate());
        assertTrue(service.getMonthlyStats(EMPTY_FILTER).isEmpty());
        assertTrue(service.getCategoryStats(EMPTY_FILTER).isEmpty());
        assertTrue(service.getVoluntaryCampaigns(EMPTY_FILTER).isEmpty());
        DetailPageResponse page = service.getDetails(EMPTY_FILTER, 0, 10, "roomCode", "asc");
        assertEquals(0, page.totalElements());
        assertEquals(0, page.totalPages());
    }

    @Test
    void overviewAndCategoriesHandleMultiplePaymentsPartialAndVoluntaryWithoutDoubleCounting() {
        Household h1 = household(1L, "P0501", "Nguyen Van A", "75.00");
        Household h2 = household(2L, "P0502", "Tran Thi B", "80.00");
        Household h3 = household(3L, "P0503", "Le Van C", "60.00");

        FeeItem serviceFee = feeItem(1L, "Phí dịch vụ 11/2026", "SERVICE", "MANDATORY_AREA", "2026-11", LocalDate.of(2026, 11, 30));
        FeeItem mgmtFee = feeItem(2L, "Phí quản lý 11/2026", "MANAGEMENT", "MANDATORY_AREA", "2026-11", LocalDate.of(2026, 11, 30));
        FeeItem charity = feeItem(3L, "Quỹ vì người nghèo", "CONTRIBUTION", "VOLUNTARY", "2026-11", LocalDate.of(2026, 11, 30));

        // h1: paid service in two installments (400k + 350k = 750k PAID), paid mgmt 500k/500k PAID -> completed
        FeeCollection c1 = collection(11L, serviceFee, h1, "750000", "750000", "PAID", LocalDateTime.of(2026, 11, 15, 10, 0));
        FeeCollection c2 = collection(12L, mgmtFee, h1, "500000", "500000", "PAID", LocalDateTime.of(2026, 11, 16, 10, 0));
        // h2: paid 300k/800k on service (PARTIAL), 0/560k on mgmt (UNPAID) -> partial household overall
        FeeCollection c3 = collection(13L, serviceFee, h2, "800000", "300000", "PARTIAL", LocalDateTime.of(2026, 11, 18, 9, 0));
        FeeCollection c4 = collection(14L, mgmtFee, h2, "560000", "0", "UNPAID", null);
        // h3: unpaid both -> unpaid household overall
        FeeCollection c5 = collection(15L, serviceFee, h3, "600000", "0", "UNPAID", null);
        // Voluntary: h1 donated 200k, h2 has an unpaid pledge record (must NOT count as debt!)
        FeeCollection c6 = collection(16L, charity, h1, "200000", "200000", "PAID", LocalDateTime.of(2026, 11, 20, 14, 0));
        FeeCollection c7 = collection(17L, charity, h2, "100000", "0", "UNPAID", null);

        List<FeePayment> payments = List.of(
                payment(1L, c1, "400000", LocalDateTime.of(2026, 11, 10, 9, 0), "Đợt 1"),
                payment(2L, c1, "350000", LocalDateTime.of(2026, 11, 15, 10, 0), "Đợt 2"),
                payment(3L, c2, "500000", LocalDateTime.of(2026, 11, 16, 10, 0), "Đóng đủ"),
                payment(4L, c3, "300000", LocalDateTime.of(2026, 11, 18, 9, 0), "Nộp một phần"),
                payment(5L, c6, "200000", LocalDateTime.of(2026, 11, 20, 14, 0), "Ủng hộ quỹ")
        );

        when(repo.findAllFeeItems()).thenReturn(List.of(serviceFee, mgmtFee, charity));
        when(repo.findAllCollectionsWithDetails()).thenReturn(List.of(c1, c2, c3, c4, c5, c6, c7));
        when(repo.findAllPaymentsWithDetails()).thenReturn(payments);

        OverviewResponse overview = service.getOverview(EMPTY_FILTER);

        // Mandatory totalDue = 750k + 500k + 800k + 560k + 600k = 3,210,000 (not doubled by 2 payments on c1!)
        assertAmount("3210000", overview.totalDue());
        // Mandatory totalCollected = 750k + 500k + 300k = 1,550,000
        assertAmount("1550000", overview.totalCollected());
        // Remaining = 3,210,000 - 1,550,000 = 1,660,000
        assertAmount("1660000", overview.totalRemaining());
        assertEquals(48.29, overview.collectionRate());
        // Voluntary collected = 200,000 (1 household)
        assertAmount("200000", overview.voluntaryCollected());
        assertAmount("1750000", overview.totalCollectedAll());
        assertEquals(3L, overview.totalHouseholds());
        assertEquals(1L, overview.completedHouseholds());
        assertEquals(1L, overview.partialHouseholds());
        assertEquals(1L, overview.unpaidHouseholds());
        assertEquals(2L, overview.incompleteHouseholds());
        assertEquals(1L, overview.voluntaryParticipatingHouseholds());
        assertEquals(5L, overview.paymentCount());

        // Category breakdown checks
        List<CategoryStatItem> categories = service.getCategoryStats(EMPTY_FILTER);
        assertEquals(3, categories.size());
        CategoryStatItem contribStat = categories.stream()
                .filter(c -> "CONTRIBUTION".equals(c.category()))
                .findFirst().orElseThrow();
        assertFalse(contribStat.mandatory());
        assertNull(contribStat.totalDue());
        assertNull(contribStat.totalRemaining());
        assertAmount("200000", contribStat.totalCollected());
        assertEquals(1L, contribStat.participatingHouseholds());
    }

    @Test
    void separatesBillingPeriodModeFromPaymentDateModeAcrossMonths() {
        Household h1 = household(1L, "P0501", "Nguyen Van A", "75.00");
        FeeItem decFee = feeItem(1L, "Phí dịch vụ 12/2026", "SERVICE", "MANDATORY_AREA", "2026-12", LocalDate.of(2026, 12, 31));
        // Dec fee paid in Jan 2027!
        FeeCollection c1 = collection(10L, decFee, h1, "750000", "750000", "PAID", LocalDateTime.of(2027, 1, 5, 10, 0));
        FeePayment p1 = payment(1L, c1, "750000", LocalDateTime.of(2027, 1, 5, 10, 0), "Nộp trễ đầu tháng 1");

        when(repo.findAllFeeItems()).thenReturn(List.of(decFee));
        when(repo.findAllCollectionsWithDetails()).thenReturn(List.of(c1));
        when(repo.findAllPaymentsWithDetails()).thenReturn(List.of(p1));

        // 1. Billing period filter: Dec 2026 has 750,000; Jan 2027 has 0
        OverviewResponse decBilling = service.getOverview(
                new StatisticsFilter(2026, 12, null, null, null, null, null, null, DateMode.BILLING_PERIOD));
        assertAmount("750000", decBilling.totalDue());
        assertAmount("750000", decBilling.totalCollected());

        OverviewResponse janBilling = service.getOverview(
                new StatisticsFilter(2027, 1, null, null, null, null, null, null, DateMode.BILLING_PERIOD));
        assertAmount("0", janBilling.totalDue());
        assertAmount("0", janBilling.totalCollected());

        // 2. Payment date filter: Dec 2026 cashflow is 0; Jan 2027 cashflow is 750,000
        OverviewResponse decCash = service.getOverview(
                new StatisticsFilter(2026, 12, null, null, null, null, null, null, DateMode.PAYMENT_DATE));
        assertAmount("0", decCash.totalCollected());

        OverviewResponse janCash = service.getOverview(
                new StatisticsFilter(2027, 1, null, null, null, null, null, null, DateMode.PAYMENT_DATE));
        assertAmount("750000", janCash.totalCollected());
        assertEquals(1L, janCash.paymentCount());

        List<MonthlyStatItem> monthlyCash = service.getMonthlyStats(
                new StatisticsFilter(null, null, null, null, null, null, null, null, DateMode.PAYMENT_DATE));
        assertEquals(1, monthlyCash.size());
        assertEquals("2027-01", monthlyCash.get(0).period());
        assertAmount("750000", monthlyCash.get(0).totalCollected());
    }

    @Test
    void voluntaryCampaignListAndDetailReturnAccurateContributors() {
        Household h1 = household(1L, "P0501", "Nguyen Van A", "75.00");
        Household h2 = household(2L, "P0502", "Tran Thi B", "80.00");
        FeeItem campaign = feeItem(5L, "Quỹ biển đảo 2026", "CONTRIBUTION", "VOLUNTARY", "2026-Q4", LocalDate.of(2026, 12, 20));

        FeeCollection c1 = collection(21L, campaign, h1, "500000", "500000", "PAID", LocalDateTime.of(2026, 12, 2, 11, 0));
        FeeCollection c2 = collection(22L, campaign, h2, "300000", "300000", "PAID", LocalDateTime.of(2026, 12, 3, 15, 0));

        FeePayment p1 = payment(1L, c1, "200000", LocalDateTime.of(2026, 12, 1, 9, 0), "Lần 1");
        FeePayment p2 = payment(2L, c1, "300000", LocalDateTime.of(2026, 12, 2, 11, 0), "Lần 2");
        FeePayment p3 = payment(3L, c2, "300000", LocalDateTime.of(2026, 12, 3, 15, 0), "Ủng hộ");

        when(repo.findAllFeeItems()).thenReturn(List.of(campaign));
        when(repo.findAllCollectionsWithDetails()).thenReturn(List.of(c1, c2));
        when(repo.findAllPaymentsWithDetails()).thenReturn(List.of(p1, p2, p3));

        List<VoluntaryCampaignSummary> list = service.getVoluntaryCampaigns(EMPTY_FILTER);
        assertEquals(1, list.size());
        assertEquals(2L, list.get(0).participatingHouseholds());
        assertAmount("800000", list.get(0).totalCollected());
        assertEquals(3L, list.get(0).contributionCount());

        VoluntaryCampaignDetail detail = service.getVoluntaryCampaignDetail(5L, EMPTY_FILTER);
        assertEquals(2, detail.contributors().size());
        assertEquals("P0501", detail.contributors().get(0).roomCode());
        assertAmount("500000", detail.contributors().get(0).totalContributed());
        assertEquals(2L, detail.contributors().get(0).paymentCount());
        assertEquals("Lần 1; Lần 2", detail.contributors().get(0).notes());
    }

    @Test
    void detailReportSupportsFilteringSortingPaginationAndFutureCategories() {
        Household h1 = household(1L, "P0501", "Nguyen Van A", "75.00");
        Household h2 = household(2L, "P0502", "Tran Thi B", "80.00");
        FeeItem parking = feeItem(9L, "Phí gửi xe tháng 11/2026", "PARKING", "MANDATORY_FIXED", "2026-11", LocalDate.of(2026, 11, 30));

        FeeCollection c1 = collection(31L, parking, h1, "140000", "140000", "PAID", LocalDateTime.of(2026, 11, 10, 8, 0));
        FeeCollection c2 = collection(32L, parking, h2, "1200000", "0", "UNPAID", null);

        when(repo.findAllFeeItems()).thenReturn(List.of(parking));
        when(repo.findAllCollectionsWithDetails()).thenReturn(List.of(c1, c2));
        when(repo.findAllPaymentsWithDetails()).thenReturn(List.of(
                payment(1L, c1, "140000", LocalDateTime.of(2026, 11, 10, 8, 0), null)));

        // Dynamic v2.0 category compatibility
        FilterOptionsResponse options = service.getFilterOptions();
        assertEquals("PARKING", options.categories().get(0).code());
        assertEquals("Phí gửi xe", options.categories().get(0).label());
        assertTrue(options.categories().get(0).mandatory());

        // Pagination + Sorting desc by amountDue
        DetailPageResponse page0 = service.getDetails(
                new StatisticsFilter(2026, 11, null, null, "PARKING", null, null, null, DateMode.BILLING_PERIOD),
                0, 1, "amountDue", "desc");
        assertEquals(2, page0.totalElements());
        assertEquals(2, page0.totalPages());
        assertEquals(1, page0.items().size());
        assertEquals("P0502", page0.items().get(0).roomCode());
        assertAmount("1340000", page0.summary().totalDue());

        // Keyword search
        DetailPageResponse filtered = service.getDetails(
                new StatisticsFilter(null, null, null, null, null, null, "PAID", "Nguyen", DateMode.BILLING_PERIOD),
                0, 10, "roomCode", "asc");
        assertEquals(1, filtered.totalElements());
        assertEquals("P0501", filtered.items().get(0).roomCode());
    }

    @Test
    void invalidMonthOrDateRangeThrowsBadRequest() {
        StatisticsFilter badMonth = new StatisticsFilter(2026, 13, null, null, null, null, null, null, DateMode.BILLING_PERIOD);
        ResponseStatusException ex1 = assertThrows(ResponseStatusException.class, () -> service.getOverview(badMonth));
        assertEquals(400, ex1.getStatusCode().value());

        StatisticsFilter badRange = new StatisticsFilter(null, null, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1),
                null, null, null, null, DateMode.BILLING_PERIOD);
        ResponseStatusException ex2 = assertThrows(ResponseStatusException.class, () -> service.getDetails(badRange, 0, 10, "roomCode", "asc"));
        assertEquals(400, ex2.getStatusCode().value());
    }

    @Test
    void paymentDateModeReportsRealRemainingBalanceNotWindowBalance() {
        Household h1 = household(1L, "P0501", "Nguyen Van A", "75.00");
        FeeItem fee = feeItem(1L, "Phí dịch vụ 12/2026", "SERVICE", "MANDATORY_AREA", "2026-12", LocalDate.of(2026, 12, 31));
        FeeCollection c1 = collection(10L, fee, h1, "750000", "750000", "PAID", LocalDateTime.of(2027, 1, 5, 10, 0));
        FeePayment p1 = payment(1L, c1, "200000", LocalDateTime.of(2026, 12, 5, 10, 0), "Dot 1");
        FeePayment p2 = payment(2L, c1, "550000", LocalDateTime.of(2027, 1, 5, 10, 0), "Dot 2");

        when(repo.findAllFeeItems()).thenReturn(List.of(fee));
        when(repo.findAllCollectionsWithDetails()).thenReturn(List.of(c1));
        when(repo.findAllPaymentsWithDetails()).thenReturn(List.of(p1, p2));

        StatisticsFilter dec = new StatisticsFilter(2026, 12, null, null, null, null, null, null, DateMode.PAYMENT_DATE);

        OverviewResponse overview = service.getOverview(dec);
        assertAmount("200000", overview.totalCollected());
        assertAmount("0", overview.totalRemaining());

        List<DetailReportRow> rows = service.getAllDetailRows(dec, "roomCode", "asc");
        assertEquals(1, rows.size());
        assertAmount("200000", rows.get(0).amountPaid());
        assertAmount("0", rows.get(0).amountRemaining());
        assertEquals("PAID", rows.get(0).status());

        List<CategoryStatItem> categories = service.getCategoryStats(dec);
        assertEquals(1, categories.size());
        assertAmount("0", categories.get(0).totalRemaining());
    }

    @Test
    void quarterBillingCycleIsNotReplacedByCreationDate() {
        FeeItem q4 = feeItem(5L, "Quỹ vì người nghèo", "CONTRIBUTION", "VOLUNTARY", "2026-Q4", null);
        // created_at in the helper is November 2026, but the cycle says Q4
        assertEquals(java.time.YearMonth.of(2026, 12), StatisticsService.resolveBillingYearMonth(q4));

        FeeItem noCycle = feeItem(6L, "Khác", "SERVICE", "MANDATORY_AREA", null, null);
        assertEquals(java.time.YearMonth.of(2026, 11), StatisticsService.resolveBillingYearMonth(noCycle));
    }
}
