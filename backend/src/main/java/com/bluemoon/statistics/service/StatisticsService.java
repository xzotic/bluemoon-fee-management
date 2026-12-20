package com.bluemoon.statistics.service;

import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.entity.FeePayment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.statistics.dto.StatisticsDtos.*;
import com.bluemoon.statistics.repository.StatisticsRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class StatisticsService {

    private static final Pattern YEAR_MONTH_PATTERN = Pattern.compile("^(\\d{4})[-/](\\d{1,2})$");
    private static final Pattern YEAR_QUARTER_PATTERN = Pattern.compile("^(\\d{4})[-/]Q([1-4])$", Pattern.CASE_INSENSITIVE);
    private static final Pattern YEAR_ONLY_PATTERN = Pattern.compile("^(\\d{4}).*$");

    private static final Map<String, String> CATEGORY_LABELS = Map.ofEntries(
            Map.entry("SERVICE", "Phí dịch vụ"),
            Map.entry("MANAGEMENT", "Phí quản lý"),
            Map.entry("CONTRIBUTION", "Đóng góp tự nguyện"),
            Map.entry("PARKING", "Phí gửi xe"),
            Map.entry("ELECTRICITY", "Tiền điện"),
            Map.entry("WATER", "Tiền nước"),
            Map.entry("INTERNET", "Internet")
    );

    private final StatisticsRepository statisticsRepository;

    public StatisticsService(StatisticsRepository statisticsRepository) {
        this.statisticsRepository = statisticsRepository;
    }

    @Transactional(readOnly = true)
    public FilterOptionsResponse getFilterOptions() {
        List<FeeItem> items = statisticsRepository.findAllFeeItems();
        List<FeePayment> payments = statisticsRepository.findAllPaymentsWithDetails();

        Set<Integer> years = new TreeSet<>(Comparator.reverseOrder());
        for (FeeItem item : items) {
            YearMonth ym = resolveBillingYearMonth(item);
            if (ym != null) {
                years.add(ym.getYear());
            } else {
                Integer y = resolveBillingYear(item);
                if (y != null) {
                    years.add(y);
                }
            }
        }
        for (FeePayment payment : payments) {
            if (payment.getPaidAt() != null) {
                years.add(payment.getPaidAt().getYear());
            }
        }

        Map<String, CategoryOption> categories = new LinkedHashMap<>();
        for (FeeItem item : items) {
            String code = normalizeUpper(item.getCategory());
            if (code != null && !categories.containsKey(code)) {
                categories.put(code, new CategoryOption(code, categoryLabel(code), isMandatory(item)));
            }
        }

        List<FeeItemOption> feeItemOptions = items.stream()
                .map(f -> new FeeItemOption(
                        f.getId(),
                        f.getName(),
                        f.getCategory(),
                        f.getBillingType(),
                        f.getBillingCycle(),
                        f.getDueDate()))
                .toList();

        return new FilterOptionsResponse(new ArrayList<>(years), new ArrayList<>(categories.values()), feeItemOptions);
    }

    @Transactional(readOnly = true)
    public OverviewResponse getOverview(StatisticsFilter filter) {
        validateFilter(filter);
        DateMode mode = filter.effectiveDateMode();
        List<FeeCollection> allCollections = statisticsRepository.findAllCollectionsWithDetails();
        List<FeePayment> allPayments = statisticsRepository.findAllPaymentsWithDetails();

        boolean voluntaryOnlyScope = isVoluntaryOnlyScope(filter);
        OverviewResponse byPeriod = buildBillingOverview(filter, allCollections, allPayments, voluntaryOnlyScope);
        if (mode != DateMode.PAYMENT_DATE) {
            return byPeriod;
        }

        // Theo ngày thực thu: chỉ số tiền đã thu đi theo ngày nộp. Phải thu, còn nợ và số hộ vẫn tính theo kỳ
        // của khoản thu với cùng bộ lọc; nếu lấy từ danh sách lần nộp thì các khoản chưa ai nộp sẽ bị mất.
        OverviewResponse cash = buildPaymentDateOverview(filter, allPayments, voluntaryOnlyScope);
        return new OverviewResponse(
                byPeriod.totalDue(),
                cash.totalCollected(),
                byPeriod.totalRemaining(),
                byPeriod.collectionRate(),
                cash.voluntaryCollected(),
                cash.totalCollectedAll(),
                byPeriod.totalHouseholds(),
                byPeriod.completedHouseholds(),
                byPeriod.partialHouseholds(),
                byPeriod.unpaidHouseholds(),
                byPeriod.incompleteHouseholds(),
                byPeriod.householdCompletionRate(),
                cash.voluntaryParticipatingHouseholds(),
                cash.paymentCount(),
                DateMode.PAYMENT_DATE.name(),
                voluntaryOnlyScope);
    }

    private OverviewResponse buildBillingOverview(
            StatisticsFilter filter,
            List<FeeCollection> allCollections,
            List<FeePayment> allPayments,
            boolean voluntaryOnlyScope) {
        List<FeeCollection> matched = filterCollectionsForBillingMode(allCollections, filter, false);
        Map<Long, List<FeePayment>> paymentsByCollection = groupPaymentsByCollection(allPayments);

        BigDecimal totalDue = BigDecimal.ZERO;
        BigDecimal totalCollected = BigDecimal.ZERO;
        BigDecimal voluntaryCollected = BigDecimal.ZERO;
        long paymentCount = 0;

        Map<Long, HouseholdObligation> householdMap = new LinkedHashMap<>();
        Set<Long> voluntaryHouseholds = new HashSet<>();

        for (FeeCollection c : matched) {
            BigDecimal paid = safeAmount(c.getAmountPaid());
            long cPayments = countPaymentsForCollection(c, paymentsByCollection);
            paymentCount += cPayments;

            if (isMandatory(c.getFeeItem())) {
                BigDecimal due = safeAmount(c.getAmountDue());
                totalDue = totalDue.add(due);
                totalCollected = totalCollected.add(paid);

                HouseholdObligation ho = householdMap.computeIfAbsent(
                        c.getHousehold().getId(), id -> new HouseholdObligation());
                ho.add(due, paid);
            } else {
                voluntaryCollected = voluntaryCollected.add(paid);
                if (paid.signum() > 0) {
                    voluntaryHouseholds.add(c.getHousehold().getId());
                }
            }
        }

        BigDecimal totalRemaining = totalDue.subtract(totalCollected).max(BigDecimal.ZERO);
        HouseholdCounts counts = countHouseholdStatuses(householdMap.values());

        return new OverviewResponse(
                totalDue,
                totalCollected,
                totalRemaining,
                rate(totalCollected, totalDue),
                voluntaryCollected,
                totalCollected.add(voluntaryCollected),
                counts.total,
                counts.completed,
                counts.partial,
                counts.unpaid,
                counts.incomplete(),
                rate(counts.completed, counts.total),
                voluntaryHouseholds.size(),
                paymentCount,
                DateMode.BILLING_PERIOD.name(),
                voluntaryOnlyScope
        );
    }

    @Transactional(readOnly = true)
    public List<MonthlyStatItem> getMonthlyStats(StatisticsFilter filter) {
        validateFilter(filter);
        DateMode mode = filter.effectiveDateMode();
        List<FeeCollection> allCollections = statisticsRepository.findAllCollectionsWithDetails();
        List<FeePayment> allPayments = statisticsRepository.findAllPaymentsWithDetails();

        if (mode == DateMode.PAYMENT_DATE) {
            return buildPaymentDateMonthlyStats(filter, allPayments);
        }

        List<FeeCollection> matched = filterCollectionsForBillingMode(allCollections, filter, false);
        Map<YearMonth, List<FeeCollection>> byMonth = new TreeMap<>();
        for (FeeCollection c : matched) {
            YearMonth ym = resolveBillingYearMonth(c.getFeeItem());
            if (ym != null) {
                byMonth.computeIfAbsent(ym, k -> new ArrayList<>()).add(c);
            }
        }

        List<MonthlyStatItem> result = new ArrayList<>();
        for (Map.Entry<YearMonth, List<FeeCollection>> entry : byMonth.entrySet()) {
            YearMonth ym = entry.getKey();
            BigDecimal due = BigDecimal.ZERO;
            BigDecimal collected = BigDecimal.ZERO;
            BigDecimal voluntary = BigDecimal.ZERO;
            Map<Long, HouseholdObligation> householdMap = new LinkedHashMap<>();

            for (FeeCollection c : entry.getValue()) {
                BigDecimal paid = safeAmount(c.getAmountPaid());
                if (isMandatory(c.getFeeItem())) {
                    BigDecimal d = safeAmount(c.getAmountDue());
                    due = due.add(d);
                    collected = collected.add(paid);
                    householdMap.computeIfAbsent(c.getHousehold().getId(), id -> new HouseholdObligation())
                            .add(d, paid);
                } else {
                    voluntary = voluntary.add(paid);
                }
            }

            BigDecimal remaining = due.subtract(collected).max(BigDecimal.ZERO);
            HouseholdCounts counts = countHouseholdStatuses(householdMap.values());
            result.add(new MonthlyStatItem(
                    ym.toString(),
                    ym.getYear(),
                    ym.getMonthValue(),
                    due,
                    collected,
                    voluntary,
                    collected.add(voluntary),
                    remaining,
                    rate(collected, due),
                    counts.total,
                    counts.completed,
                    counts.partial,
                    counts.unpaid,
                    counts.incomplete()
            ));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<CategoryStatItem> getCategoryStats(StatisticsFilter filter) {
        validateFilter(filter);
        DateMode mode = filter.effectiveDateMode();
        List<FeeCollection> allCollections = statisticsRepository.findAllCollectionsWithDetails();
        List<FeePayment> allPayments = statisticsRepository.findAllPaymentsWithDetails();

        List<CategoryStatItem> byPeriod = buildBillingCategoryStats(filter, allCollections, allPayments);
        if (mode != DateMode.PAYMENT_DATE) {
            return byPeriod;
        }

        // Giống phần tổng quan: tiền thu theo ngày nộp, còn phải thu / còn nợ / số hộ theo kỳ của khoản thu.
        // Loại phí bắt buộc chưa có lần nộp nào trong khoảng ngày vẫn hiện, với số đã thu bằng 0.
        Map<String, CategoryStatItem> cashByCategory = new LinkedHashMap<>();
        for (CategoryStatItem item : buildPaymentDateCategoryStats(filter, allPayments)) {
            cashByCategory.put(item.category(), item);
        }
        List<CategoryStatItem> result = new ArrayList<>();
        for (CategoryStatItem period : byPeriod) {
            CategoryStatItem cash = cashByCategory.remove(period.category());
            if (!period.mandatory()) {
                if (cash != null) {
                    result.add(cash);
                }
                continue;
            }
            result.add(new CategoryStatItem(
                    period.category(),
                    period.categoryLabel(),
                    period.billingType(),
                    true,
                    period.feeItemCount(),
                    period.collectionCount(),
                    period.totalDue(),
                    cash != null ? cash.totalCollected() : BigDecimal.ZERO,
                    period.totalRemaining(),
                    period.collectionRate(),
                    cash != null ? cash.participatingHouseholds() : 0,
                    period.completedHouseholds(),
                    period.incompleteHouseholds(),
                    cash != null ? cash.paymentCount() : 0));
        }
        // Tiền về trong khoảng ngày cho loại phí không có khoản nào thuộc kỳ đang lọc (ví dụ nộp trễ phí tháng trước):
        // chỉ giữ số đã thu, không gán phải thu / còn nợ của kỳ khác vào đây.
        for (CategoryStatItem cash : cashByCategory.values()) {
            result.add(!cash.mandatory() ? cash : new CategoryStatItem(
                    cash.category(), cash.categoryLabel(), cash.billingType(), true,
                    cash.feeItemCount(), cash.collectionCount(),
                    BigDecimal.ZERO, cash.totalCollected(), BigDecimal.ZERO, 0.0,
                    cash.participatingHouseholds(), 0, 0, cash.paymentCount()));
        }
        result.sort(Comparator.comparing(CategoryStatItem::totalCollected).reversed());
        return result;
    }

    private List<CategoryStatItem> buildBillingCategoryStats(
            StatisticsFilter filter,
            List<FeeCollection> allCollections,
            List<FeePayment> allPayments) {
        List<FeeCollection> matched = filterCollectionsForBillingMode(allCollections, filter, false);
        Map<Long, List<FeePayment>> paymentsByCollection = groupPaymentsByCollection(allPayments);

        Map<String, List<FeeCollection>> byCategory = new LinkedHashMap<>();
        for (FeeCollection c : matched) {
            String cat = normalizeUpper(c.getFeeItem().getCategory());
            if (cat != null) {
                byCategory.computeIfAbsent(cat, k -> new ArrayList<>()).add(c);
            }
        }

        List<CategoryStatItem> result = new ArrayList<>();
        for (Map.Entry<String, List<FeeCollection>> entry : byCategory.entrySet()) {
            String cat = entry.getKey();
            List<FeeCollection> cols = entry.getValue();
            FeeItem sample = cols.get(0).getFeeItem();
            boolean mandatory = isMandatory(sample);

            Set<Long> feeItemIds = new HashSet<>();
            Set<Long> participatingHouseholds = new HashSet<>();
            Map<Long, HouseholdObligation> householdMap = new LinkedHashMap<>();
            BigDecimal due = BigDecimal.ZERO;
            BigDecimal collected = BigDecimal.ZERO;
            long paymentCount = 0;

            for (FeeCollection c : cols) {
                feeItemIds.add(c.getFeeItem().getId());
                BigDecimal paid = safeAmount(c.getAmountPaid());
                collected = collected.add(paid);
                paymentCount += countPaymentsForCollection(c, paymentsByCollection);

                if (paid.signum() > 0) {
                    participatingHouseholds.add(c.getHousehold().getId());
                }
                if (mandatory) {
                    BigDecimal d = safeAmount(c.getAmountDue());
                    due = due.add(d);
                    householdMap.computeIfAbsent(c.getHousehold().getId(), id -> new HouseholdObligation())
                            .add(d, paid);
                }
            }

            BigDecimal remaining = mandatory ? due.subtract(collected).max(BigDecimal.ZERO) : null;
            HouseholdCounts counts = mandatory ? countHouseholdStatuses(householdMap.values()) : new HouseholdCounts(0, 0, 0, 0);

            result.add(new CategoryStatItem(
                    cat,
                    categoryLabel(cat),
                    sample.getBillingType(),
                    mandatory,
                    feeItemIds.size(),
                    cols.size(),
                    mandatory ? due : null,
                    collected,
                    remaining,
                    mandatory ? rate(collected, due) : 0.0,
                    participatingHouseholds.size(),
                    counts.completed,
                    counts.incomplete(),
                    paymentCount
            ));
        }

        result.sort(Comparator.comparing(CategoryStatItem::totalCollected).reversed());
        return result;
    }

    @Transactional(readOnly = true)
    public List<VoluntaryCampaignSummary> getVoluntaryCampaigns(StatisticsFilter filter) {
        validateFilter(filter);
        DateMode mode = filter.effectiveDateMode();
        List<FeeItem> allItems = statisticsRepository.findAllFeeItems();
        List<FeeCollection> allCollections = statisticsRepository.findAllCollectionsWithDetails();
        List<FeePayment> allPayments = statisticsRepository.findAllPaymentsWithDetails();

        Map<Long, List<FeeCollection>> collectionsByFeeItem = allCollections.stream()
                .collect(Collectors.groupingBy(c -> c.getFeeItem().getId()));
        Map<Long, List<FeePayment>> paymentsByCollection = groupPaymentsByCollection(allPayments);

        List<VoluntaryCampaignSummary> result = new ArrayList<>();
        for (FeeItem item : allItems) {
            if (isMandatory(item)) {
                continue;
            }
            if (filter.feeItemId() != null && !filter.feeItemId().equals(item.getId())) {
                continue;
            }
            if (mode == DateMode.BILLING_PERIOD && !matchesFeeItemDateFilter(item, filter)) {
                continue;
            }

            List<FeeCollection> itemCollections = collectionsByFeeItem.getOrDefault(item.getId(), List.of());
            BigDecimal totalCollected = BigDecimal.ZERO;
            Set<Long> participatingHouseholds = new HashSet<>();
            long contributionCount = 0;

            if (mode == DateMode.PAYMENT_DATE) {
                for (FeeCollection c : itemCollections) {
                    List<FeePayment> matchingPayments = paymentsByCollection.getOrDefault(c.getId(), List.of()).stream()
                            .filter(p -> matchesPaymentDateFilter(p, filter))
                            .toList();
                    if (!matchingPayments.isEmpty()) {
                        BigDecimal sum = matchingPayments.stream()
                                .map(p -> safeAmount(p.getAmount()))
                                .reduce(BigDecimal.ZERO, BigDecimal::add);
                        if (sum.signum() > 0) {
                            totalCollected = totalCollected.add(sum);
                            participatingHouseholds.add(c.getHousehold().getId());
                            contributionCount += matchingPayments.size();
                        }
                    }
                }
            } else {
                for (FeeCollection c : itemCollections) {
                    BigDecimal paid = safeAmount(c.getAmountPaid());
                    if (paid.signum() > 0) {
                        totalCollected = totalCollected.add(paid);
                        participatingHouseholds.add(c.getHousehold().getId());
                        contributionCount += countPaymentsForCollection(c, paymentsByCollection);
                    }
                }
            }

            LocalDate startDate = item.getCreatedAt() != null ? item.getCreatedAt().toLocalDate() : null;
            result.add(new VoluntaryCampaignSummary(
                    item.getId(),
                    item.getName(),
                    item.getBillingCycle(),
                    item.getDescription(),
                    startDate,
                    item.getDueDate(),
                    participatingHouseholds.size(),
                    totalCollected,
                    contributionCount
            ));
        }

        return result;
    }

    @Transactional(readOnly = true)
    public VoluntaryCampaignDetail getVoluntaryCampaignDetail(Long feeItemId, StatisticsFilter filter) {
        validateFilter(filter);
        FeeItem item = statisticsRepository.findAllFeeItems().stream()
                .filter(f -> f.getId().equals(feeItemId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đóng góp"));
        if (isMandatory(item)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoản thu này không phải đợt đóng góp tự nguyện");
        }

        DateMode mode = filter.effectiveDateMode();
        List<FeeCollection> itemCollections = statisticsRepository.findAllCollectionsWithDetails().stream()
                .filter(c -> c.getFeeItem().getId().equals(feeItemId))
                .toList();
        Map<Long, List<FeePayment>> paymentsByCollection = groupPaymentsByCollection(
                statisticsRepository.findAllPaymentsWithDetails());

        List<VoluntaryContributorRow> contributors = new ArrayList<>();
        BigDecimal totalCollected = BigDecimal.ZERO;
        long totalContributionCount = 0;

        for (FeeCollection c : itemCollections) {
            List<FeePayment> colPayments = paymentsByCollection.getOrDefault(c.getId(), List.of());
            List<FeePayment> filteredPayments = mode == DateMode.PAYMENT_DATE
                    ? colPayments.stream().filter(p -> matchesPaymentDateFilter(p, filter)).toList()
                    : colPayments;

            BigDecimal paid = mode == DateMode.PAYMENT_DATE
                    ? filteredPayments.stream().map(p -> safeAmount(p.getAmount())).reduce(BigDecimal.ZERO, BigDecimal::add)
                    : safeAmount(c.getAmountPaid());

            if (paid.signum() <= 0) {
                continue;
            }

            long pCount = mode == DateMode.PAYMENT_DATE
                    ? filteredPayments.size()
                    : countPaymentsForCollection(c, paymentsByCollection);
            LocalDateTime lastPaidAt = filteredPayments.stream()
                    .map(FeePayment::getPaidAt)
                    .filter(Objects::nonNull)
                    .max(LocalDateTime::compareTo)
                    .orElse(c.getPaidAt());
            String notes = filteredPayments.stream()
                    .map(FeePayment::getNote)
                    .filter(n -> n != null && !n.isBlank())
                    .distinct()
                    .collect(Collectors.joining("; "));

            Household h = c.getHousehold();
            contributors.add(new VoluntaryContributorRow(
                    h.getId(),
                    h.getApartment().getRoomCode(),
                    h.getHeadOfHousehold(),
                    h.getPhone(),
                    paid,
                    pCount,
                    lastPaidAt,
                    notes.isBlank() ? null : notes
            ));
            totalCollected = totalCollected.add(paid);
            totalContributionCount += pCount;
        }

        contributors.sort(Comparator.comparing(VoluntaryContributorRow::totalContributed).reversed()
                .thenComparing(VoluntaryContributorRow::roomCode));

        LocalDate startDate = item.getCreatedAt() != null ? item.getCreatedAt().toLocalDate() : null;
        VoluntaryCampaignSummary summary = new VoluntaryCampaignSummary(
                item.getId(),
                item.getName(),
                item.getBillingCycle(),
                item.getDescription(),
                startDate,
                item.getDueDate(),
                contributors.size(),
                totalCollected,
                totalContributionCount
        );
        return new VoluntaryCampaignDetail(summary, contributors);
    }

    @Transactional(readOnly = true)
    public DetailPageResponse getDetails(
            StatisticsFilter filter,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        validateFilter(filter);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 200);

        List<DetailReportRow> allRows = getAllDetailRows(filter, sortBy, sortDir);
        DetailSummary summary = summarizeDetails(allRows);

        int fromIndex = Math.min(safePage * safeSize, allRows.size());
        int toIndex = Math.min(fromIndex + safeSize, allRows.size());
        List<DetailReportRow> pageItems = allRows.subList(fromIndex, toIndex);
        int totalPages = allRows.isEmpty() ? 0 : (int) Math.ceil((double) allRows.size() / safeSize);

        return new DetailPageResponse(pageItems, safePage, safeSize, allRows.size(), totalPages, summary);
    }

    @Transactional(readOnly = true)
    public List<DetailReportRow> getAllDetailRows(StatisticsFilter filter, String sortBy, String sortDir) {
        validateFilter(filter);
        DateMode mode = filter.effectiveDateMode();
        List<FeeCollection> allCollections = statisticsRepository.findAllCollectionsWithDetails();
        List<FeePayment> allPayments = statisticsRepository.findAllPaymentsWithDetails();
        Map<Long, List<FeePayment>> paymentsByCollection = groupPaymentsByCollection(allPayments);

        String statusFilter = normalizeUpper(filter.status());
        String keyword = blankToNull(filter.keyword());
        String categoryFilter = normalizeUpper(filter.category());

        List<DetailReportRow> rows = new ArrayList<>();

        if (mode == DateMode.PAYMENT_DATE) {
            Map<Long, List<FeePayment>> matchingByCollection = new LinkedHashMap<>();
            for (FeePayment p : allPayments) {
                FeeCollection c = p.getCollection();
                FeeItem f = c.getFeeItem();
                if (!matchesFeeItemAttributeFilter(f, categoryFilter, filter.feeItemId())) {
                    continue;
                }
                if (!matchesKeyword(c, keyword)) {
                    continue;
                }
                if (!matchesPaymentDateFilter(p, filter)) {
                    continue;
                }
                matchingByCollection.computeIfAbsent(c.getId(), k -> new ArrayList<>()).add(p);
            }

            for (List<FeePayment> paymentList : matchingByCollection.values()) {
                FeeCollection c = paymentList.get(0).getCollection();
                BigDecimal paidInWindow = paymentList.stream()
                        .map(p -> safeAmount(p.getAmount()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                LocalDateTime lastPaid = paymentList.stream()
                        .map(FeePayment::getPaidAt)
                        .filter(Objects::nonNull)
                        .max(LocalDateTime::compareTo)
                        .orElse(c.getPaidAt());
                DetailReportRow row = toDetailRow(c, paidInWindow, paymentList.size(), lastPaid);
                if (statusFilter == null || statusFilter.equals(row.status())) {
                    rows.add(row);
                }
            }
        } else {
            List<FeeCollection> matched = filterCollectionsForBillingMode(allCollections, filter, true);
            for (FeeCollection c : matched) {
                List<FeePayment> colPayments = paymentsByCollection.getOrDefault(c.getId(), List.of());
                LocalDateTime lastPaid = colPayments.stream()
                        .map(FeePayment::getPaidAt)
                        .filter(Objects::nonNull)
                        .max(LocalDateTime::compareTo)
                        .orElse(c.getPaidAt());
                long pCount = countPaymentsForCollection(c, paymentsByCollection);
                DetailReportRow row = toDetailRow(c, safeAmount(c.getAmountPaid()), pCount, lastPaid);
                if (statusFilter == null || statusFilter.equals(row.status())) {
                    rows.add(row);
                }
            }
        }

        Comparator<DetailReportRow> comparator = buildDetailComparator(sortBy, sortDir);
        rows.sort(comparator);
        return rows;
    }

    public DetailSummary summarizeDetails(List<DetailReportRow> rows) {
        BigDecimal totalDue = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        BigDecimal totalRemaining = BigDecimal.ZERO;
        BigDecimal voluntaryCollected = BigDecimal.ZERO;

        for (DetailReportRow r : rows) {
            if ("VOLUNTARY".equalsIgnoreCase(r.billingType())) {
                voluntaryCollected = voluntaryCollected.add(safeAmount(r.amountPaid()));
            } else {
                totalDue = totalDue.add(safeAmount(r.amountDue()));
                totalPaid = totalPaid.add(safeAmount(r.amountPaid()));
                totalRemaining = totalRemaining.add(safeAmount(r.amountRemaining()));
            }
        }
        return new DetailSummary(totalDue, totalPaid, totalRemaining, voluntaryCollected);
    }

    // ---------- Tổng hợp theo ngày thực thu ----------

    private OverviewResponse buildPaymentDateOverview(
            StatisticsFilter filter,
            List<FeePayment> allPayments,
            boolean voluntaryOnlyScope) {
        String categoryFilter = normalizeUpper(filter.category());
        String keyword = blankToNull(filter.keyword());

        Map<Long, List<FeePayment>> byCollection = new LinkedHashMap<>();
        for (FeePayment p : allPayments) {
            FeeCollection c = p.getCollection();
            if (!matchesFeeItemAttributeFilter(c.getFeeItem(), categoryFilter, filter.feeItemId())) {
                continue;
            }
            if (!matchesKeyword(c, keyword)) {
                continue;
            }
            if (!matchesPaymentDateFilter(p, filter)) {
                continue;
            }
            byCollection.computeIfAbsent(c.getId(), k -> new ArrayList<>()).add(p);
        }

        BigDecimal totalDue = BigDecimal.ZERO;
        BigDecimal totalCollected = BigDecimal.ZERO;
        BigDecimal voluntaryCollected = BigDecimal.ZERO;
        BigDecimal totalRemaining = BigDecimal.ZERO;
        long paymentCount = 0;

        Map<Long, HouseholdObligation> householdMap = new LinkedHashMap<>();
        Set<Long> voluntaryHouseholds = new HashSet<>();

        for (List<FeePayment> colPayments : byCollection.values()) {
            FeeCollection c = colPayments.get(0).getCollection();
            BigDecimal paidInWindow = colPayments.stream()
                    .map(p -> safeAmount(p.getAmount()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            paymentCount += colPayments.size();

            if (isMandatory(c.getFeeItem())) {
                BigDecimal due = safeAmount(c.getAmountDue());
                totalDue = totalDue.add(due);
                totalCollected = totalCollected.add(paidInWindow);
                totalRemaining = totalRemaining.add(due.subtract(safeAmount(c.getAmountPaid())).max(BigDecimal.ZERO));
                householdMap.computeIfAbsent(c.getHousehold().getId(), id -> new HouseholdObligation())
                        .add(due, safeAmount(c.getAmountPaid()));
            } else {
                voluntaryCollected = voluntaryCollected.add(paidInWindow);
                if (paidInWindow.signum() > 0) {
                    voluntaryHouseholds.add(c.getHousehold().getId());
                }
            }
        }

        HouseholdCounts counts = countHouseholdStatuses(householdMap.values());

        return new OverviewResponse(
                totalDue,
                totalCollected,
                totalRemaining,
                rate(totalCollected, totalDue),
                voluntaryCollected,
                totalCollected.add(voluntaryCollected),
                counts.total,
                counts.completed,
                counts.partial,
                counts.unpaid,
                counts.incomplete(),
                rate(counts.completed, counts.total),
                voluntaryHouseholds.size(),
                paymentCount,
                DateMode.PAYMENT_DATE.name(),
                voluntaryOnlyScope
        );
    }

    private List<MonthlyStatItem> buildPaymentDateMonthlyStats(
            StatisticsFilter filter,
            List<FeePayment> allPayments) {
        String categoryFilter = normalizeUpper(filter.category());
        String keyword = blankToNull(filter.keyword());

        Map<YearMonth, List<FeePayment>> byMonth = new TreeMap<>();
        for (FeePayment p : allPayments) {
            if (p.getPaidAt() == null) {
                continue;
            }
            FeeCollection c = p.getCollection();
            if (!matchesFeeItemAttributeFilter(c.getFeeItem(), categoryFilter, filter.feeItemId())) {
                continue;
            }
            if (!matchesKeyword(c, keyword)) {
                continue;
            }
            if (!matchesPaymentDateFilter(p, filter)) {
                continue;
            }
            byMonth.computeIfAbsent(YearMonth.from(p.getPaidAt()), k -> new ArrayList<>()).add(p);
        }

        List<MonthlyStatItem> result = new ArrayList<>();
        for (Map.Entry<YearMonth, List<FeePayment>> entry : byMonth.entrySet()) {
            YearMonth ym = entry.getKey();
            BigDecimal mandatoryCollected = BigDecimal.ZERO;
            BigDecimal voluntaryCollected = BigDecimal.ZERO;
            Map<Long, FeeCollection> distinctMandatoryCols = new LinkedHashMap<>();

            for (FeePayment p : entry.getValue()) {
                FeeCollection c = p.getCollection();
                BigDecimal amt = safeAmount(p.getAmount());
                if (isMandatory(c.getFeeItem())) {
                    mandatoryCollected = mandatoryCollected.add(amt);
                    distinctMandatoryCols.putIfAbsent(c.getId(), c);
                } else {
                    voluntaryCollected = voluntaryCollected.add(amt);
                }
            }

            Map<Long, HouseholdObligation> householdMap = new LinkedHashMap<>();
            for (FeeCollection c : distinctMandatoryCols.values()) {
                householdMap.computeIfAbsent(c.getHousehold().getId(), id -> new HouseholdObligation())
                        .add(safeAmount(c.getAmountDue()), safeAmount(c.getAmountPaid()));
            }
            HouseholdCounts counts = countHouseholdStatuses(householdMap.values());

            result.add(new MonthlyStatItem(
                    ym.toString(),
                    ym.getYear(),
                    ym.getMonthValue(),
                    BigDecimal.ZERO,
                    mandatoryCollected,
                    voluntaryCollected,
                    mandatoryCollected.add(voluntaryCollected),
                    BigDecimal.ZERO,
                    0.0,
                    counts.total,
                    counts.completed,
                    counts.partial,
                    counts.unpaid,
                    counts.incomplete()
            ));
        }
        return result;
    }

    private List<CategoryStatItem> buildPaymentDateCategoryStats(
            StatisticsFilter filter,
            List<FeePayment> allPayments) {
        String categoryFilter = normalizeUpper(filter.category());
        String keyword = blankToNull(filter.keyword());

        Map<String, List<FeePayment>> byCategory = new LinkedHashMap<>();
        for (FeePayment p : allPayments) {
            FeeCollection c = p.getCollection();
            if (!matchesFeeItemAttributeFilter(c.getFeeItem(), categoryFilter, filter.feeItemId())) {
                continue;
            }
            if (!matchesKeyword(c, keyword)) {
                continue;
            }
            if (!matchesPaymentDateFilter(p, filter)) {
                continue;
            }
            String cat = normalizeUpper(c.getFeeItem().getCategory());
            if (cat != null) {
                byCategory.computeIfAbsent(cat, k -> new ArrayList<>()).add(p);
            }
        }

        List<CategoryStatItem> result = new ArrayList<>();
        for (Map.Entry<String, List<FeePayment>> entry : byCategory.entrySet()) {
            String cat = entry.getKey();
            List<FeePayment> payments = entry.getValue();
            FeeItem sample = payments.get(0).getCollection().getFeeItem();
            boolean mandatory = isMandatory(sample);

            Set<Long> feeItemIds = new HashSet<>();
            Set<Long> participatingHouseholds = new HashSet<>();
            Map<Long, FeeCollection> distinctCols = new LinkedHashMap<>();
            BigDecimal collected = BigDecimal.ZERO;

            for (FeePayment p : payments) {
                FeeCollection c = p.getCollection();
                feeItemIds.add(c.getFeeItem().getId());
                distinctCols.putIfAbsent(c.getId(), c);
                BigDecimal amt = safeAmount(p.getAmount());
                collected = collected.add(amt);
                if (amt.signum() > 0) {
                    participatingHouseholds.add(c.getHousehold().getId());
                }
            }

            BigDecimal due = BigDecimal.ZERO;
            BigDecimal remainingActual = BigDecimal.ZERO;
            Map<Long, HouseholdObligation> householdMap = new LinkedHashMap<>();
            if (mandatory) {
                for (FeeCollection c : distinctCols.values()) {
                    BigDecimal d = safeAmount(c.getAmountDue());
                    due = due.add(d);
                    remainingActual = remainingActual.add(d.subtract(safeAmount(c.getAmountPaid())).max(BigDecimal.ZERO));
                    householdMap.computeIfAbsent(c.getHousehold().getId(), id -> new HouseholdObligation())
                            .add(d, safeAmount(c.getAmountPaid()));
                }
            }
            HouseholdCounts counts = mandatory ? countHouseholdStatuses(householdMap.values()) : new HouseholdCounts(0, 0, 0, 0);

            result.add(new CategoryStatItem(
                    cat,
                    categoryLabel(cat),
                    sample.getBillingType(),
                    mandatory,
                    feeItemIds.size(),
                    distinctCols.size(),
                    mandatory ? due : null,
                    collected,
                    mandatory ? remainingActual : null,
                    mandatory ? rate(collected, due) : 0.0,
                    participatingHouseholds.size(),
                    counts.completed,
                    counts.incomplete(),
                    payments.size()
            ));
        }

        result.sort(Comparator.comparing(CategoryStatItem::totalCollected).reversed());
        return result;
    }

    // ---------- Lọc và hàm phụ ----------

    private void validateFilter(StatisticsFilter filter) {
        if (filter.month() != null && (filter.month() < 1 || filter.month() > 12)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tháng phải nằm trong khoảng từ 1 đến 12");
        }
        if (filter.fromDate() != null && filter.toDate() != null && filter.fromDate().isAfter(filter.toDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày bắt đầu không được lớn hơn ngày kết thúc");
        }
    }

    private List<FeeCollection> filterCollectionsForBillingMode(
            List<FeeCollection> allCollections,
            StatisticsFilter filter,
            boolean includeStatusFilter) {
        String categoryFilter = normalizeUpper(filter.category());
        String statusFilter = includeStatusFilter ? normalizeUpper(filter.status()) : null;
        String keyword = blankToNull(filter.keyword());

        List<FeeCollection> result = new ArrayList<>();
        for (FeeCollection c : allCollections) {
            FeeItem f = c.getFeeItem();
            if (!matchesFeeItemAttributeFilter(f, categoryFilter, filter.feeItemId())) {
                continue;
            }
            if (!matchesFeeItemDateFilter(f, filter)) {
                continue;
            }
            if (!matchesKeyword(c, keyword)) {
                continue;
            }
            if (statusFilter != null && !statusFilter.equalsIgnoreCase(c.getStatus())) {
                continue;
            }
            result.add(c);
        }
        return result;
    }

    private boolean matchesFeeItemAttributeFilter(FeeItem f, String categoryFilter, Long feeItemId) {
        if (categoryFilter != null && !categoryFilter.equalsIgnoreCase(f.getCategory())) {
            return false;
        }
        if (feeItemId != null && !feeItemId.equals(f.getId())) {
            return false;
        }
        return true;
    }

    private boolean matchesFeeItemDateFilter(FeeItem f, StatisticsFilter filter) {
        YearMonth ym = resolveBillingYearMonth(f);
        Integer itemYear = ym != null ? ym.getYear() : resolveBillingYear(f);

        if (filter.year() != null) {
            if (itemYear == null || !filter.year().equals(itemYear)) {
                return false;
            }
        }
        if (filter.month() != null) {
            if (ym == null || ym.getMonthValue() != filter.month()) {
                return false;
            }
        }
        if (filter.fromDate() != null || filter.toDate() != null) {
            // Khoản có kỳ theo tháng/quý thì xét cả tháng của kỳ, giống như khi lọc theo tháng:
            // "Tiền điện tháng 11" (hạn nộp 10/12) thuộc khoảng 01/11 – 30/11.
            YearMonth cycleMonth = billingCycleYearMonth(f);
            LocalDate periodStart;
            LocalDate periodEnd;
            if (cycleMonth != null) {
                periodStart = cycleMonth.atDay(1);
                periodEnd = cycleMonth.atEndOfMonth();
            } else {
                periodStart = periodEnd = resolveBillingEffectiveDate(f, ym);
                if (periodStart == null) {
                    return false;
                }
            }
            if (filter.fromDate() != null && periodEnd.isBefore(filter.fromDate())) {
                return false;
            }
            if (filter.toDate() != null && periodStart.isAfter(filter.toDate())) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesPaymentDateFilter(FeePayment p, StatisticsFilter filter) {
        if (p.getPaidAt() == null) {
            return false;
        }
        LocalDate d = p.getPaidAt().toLocalDate();
        if (filter.year() != null && d.getYear() != filter.year()) {
            return false;
        }
        if (filter.month() != null && d.getMonthValue() != filter.month()) {
            return false;
        }
        if (filter.fromDate() != null && d.isBefore(filter.fromDate())) {
            return false;
        }
        if (filter.toDate() != null && d.isAfter(filter.toDate())) {
            return false;
        }
        return true;
    }

    private boolean matchesKeyword(FeeCollection c, String keyword) {
        if (keyword == null) {
            return true;
        }
        String kw = keyword.toLowerCase(Locale.ROOT);
        String room = c.getHousehold().getApartment().getRoomCode();
        String head = c.getHousehold().getHeadOfHousehold();
        String feeName = c.getFeeItem().getName();
        return (room != null && room.toLowerCase(Locale.ROOT).contains(kw))
                || (head != null && head.toLowerCase(Locale.ROOT).contains(kw))
                || (feeName != null && feeName.toLowerCase(Locale.ROOT).contains(kw));
    }

    private boolean isVoluntaryOnlyScope(StatisticsFilter filter) {
        if ("CONTRIBUTION".equalsIgnoreCase(filter.category())) {
            return true;
        }
        if (filter.feeItemId() != null) {
            return statisticsRepository.findAllFeeItems().stream()
                    .filter(f -> f.getId().equals(filter.feeItemId()))
                    .findFirst()
                    .map(f -> !isMandatory(f))
                    .orElse(false);
        }
        return false;
    }

    private DetailReportRow toDetailRow(
            FeeCollection c,
            BigDecimal paidAmount,
            long paymentCount,
            LocalDateTime lastPaidAt) {
        FeeItem f = c.getFeeItem();
        Household h = c.getHousehold();
        boolean mandatory = isMandatory(f);

        BigDecimal due = mandatory ? safeAmount(c.getAmountDue()) : null;
        BigDecimal paid = safeAmount(paidAmount);
        // Số còn lại là số thực còn nợ của khoản, kể cả khi 'paid' chỉ tính trong khoảng ngày đang lọc.
        BigDecimal remaining = mandatory ? due.subtract(safeAmount(c.getAmountPaid())).max(BigDecimal.ZERO) : BigDecimal.ZERO;

        String periodLabel = blankToNull(f.getBillingCycle());
        if (periodLabel == null && f.getDueDate() != null) {
            periodLabel = f.getDueDate().toString();
        } else if (periodLabel == null && f.getCreatedAt() != null) {
            periodLabel = YearMonth.from(f.getCreatedAt()).toString();
        }

        return new DetailReportRow(
                c.getId(),
                f.getId(),
                h.getApartment().getRoomCode(),
                h.getHeadOfHousehold(),
                f.getName(),
                f.getCategory(),
                categoryLabel(f.getCategory()),
                f.getBillingType(),
                periodLabel != null ? periodLabel : "—",
                due,
                paid,
                remaining,
                c.getStatus(),
                lastPaidAt,
                paymentCount
        );
    }

    private Comparator<DetailReportRow> buildDetailComparator(String sortBy, String sortDir) {
        String field = blankToNull(sortBy) == null ? "roomCode" : sortBy.trim();
        boolean desc = "desc".equalsIgnoreCase(sortDir);

        Comparator<DetailReportRow> base = switch (field) {
            case "headOfHousehold" -> Comparator.comparing(DetailReportRow::headOfHousehold, Comparator.nullsLast(String::compareToIgnoreCase));
            case "feeItemName" -> Comparator.comparing(DetailReportRow::feeItemName, Comparator.nullsLast(String::compareToIgnoreCase));
            case "category" -> Comparator.comparing(DetailReportRow::category, Comparator.nullsLast(String::compareToIgnoreCase));
            case "periodLabel" -> Comparator.comparing(DetailReportRow::periodLabel, Comparator.nullsLast(String::compareToIgnoreCase));
            case "amountDue" -> Comparator.comparing(r -> safeAmount(r.amountDue()));
            case "amountPaid" -> Comparator.comparing(r -> safeAmount(r.amountPaid()));
            case "amountRemaining" -> Comparator.comparing(r -> safeAmount(r.amountRemaining()));
            case "status" -> Comparator.comparing(DetailReportRow::status, Comparator.nullsLast(String::compareToIgnoreCase));
            case "lastPaidAt" -> Comparator.comparing(DetailReportRow::lastPaidAt, Comparator.nullsLast(LocalDateTime::compareTo));
            default -> Comparator.comparing(DetailReportRow::roomCode, Comparator.nullsLast(String::compareToIgnoreCase));
        };

        Comparator<DetailReportRow> tied = base
                .thenComparing(DetailReportRow::roomCode, Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparing(DetailReportRow::collectionId, Comparator.nullsLast(Long::compareTo));
        return desc ? tied.reversed() : tied;
    }

    private Map<Long, List<FeePayment>> groupPaymentsByCollection(List<FeePayment> payments) {
        return payments.stream().collect(Collectors.groupingBy(p -> p.getCollection().getId()));
    }

    private long countPaymentsForCollection(FeeCollection c, Map<Long, List<FeePayment>> paymentsByCollection) {
        List<FeePayment> list = paymentsByCollection.get(c.getId());
        if (list != null && !list.isEmpty()) {
            return list.size();
        }
        return safeAmount(c.getAmountPaid()).signum() > 0 ? 1L : 0L;
    }

    static YearMonth resolveBillingYearMonth(FeeItem item) {
        YearMonth fromCycle = billingCycleYearMonth(item);
        if (fromCycle != null) {
            return fromCycle;
        }
        if (item.getDueDate() != null) {
            return YearMonth.from(item.getDueDate());
        }
        if (item.getCreatedAt() != null) {
            return YearMonth.from(item.getCreatedAt());
        }
        return null;
    }

    /** Tháng lấy từ kỳ thu ("2026-11", hoặc tháng cuối quý với "2026-Q4"); null nếu kỳ không ghi tháng/quý. */
    static YearMonth billingCycleYearMonth(FeeItem item) {
        String cycle = blankToNull(item.getBillingCycle());
        if (cycle != null) {
            Matcher ymMatcher = YEAR_MONTH_PATTERN.matcher(cycle);
            if (ymMatcher.matches()) {
                int y = Integer.parseInt(ymMatcher.group(1));
                int m = Integer.parseInt(ymMatcher.group(2));
                if (m >= 1 && m <= 12) {
                    return YearMonth.of(y, m);
                }
            }
            // Kỳ theo quý như "2026-Q4" được ưu tiên hơn ngày tạo (dòng nào cũng có ngày tạo).
            Matcher qMatcher = YEAR_QUARTER_PATTERN.matcher(cycle);
            if (qMatcher.matches()) {
                int y = Integer.parseInt(qMatcher.group(1));
                int q = Integer.parseInt(qMatcher.group(2));
                return YearMonth.of(y, q * 3);
            }
        }
        return null;
    }

    static Integer resolveBillingYear(FeeItem item) {
        String cycle = blankToNull(item.getBillingCycle());
        if (cycle != null) {
            Matcher yMatcher = YEAR_ONLY_PATTERN.matcher(cycle);
            if (yMatcher.matches()) {
                return Integer.parseInt(yMatcher.group(1));
            }
        }
        if (item.getDueDate() != null) {
            return item.getDueDate().getYear();
        }
        if (item.getCreatedAt() != null) {
            return item.getCreatedAt().getYear();
        }
        return null;
    }

    static LocalDate resolveBillingEffectiveDate(FeeItem item, YearMonth ym) {
        if (item.getDueDate() != null) {
            return item.getDueDate();
        }
        if (ym != null) {
            return ym.atDay(1);
        }
        if (item.getCreatedAt() != null) {
            return item.getCreatedAt().toLocalDate();
        }
        return null;
    }

    public static boolean isMandatory(FeeItem item) {
        if (item == null) {
            return true;
        }
        if ("VOLUNTARY".equalsIgnoreCase(item.getBillingType())) {
            return false;
        }
        return !"CONTRIBUTION".equalsIgnoreCase(item.getCategory());
    }

    public static String categoryLabel(String category) {
        if (category == null) {
            return "Khác";
        }
        return CATEGORY_LABELS.getOrDefault(category.trim().toUpperCase(Locale.ROOT), category);
    }

    private static BigDecimal safeAmount(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static double rate(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.signum() <= 0 || numerator == null) {
            return 0.0;
        }
        return numerator.multiply(BigDecimal.valueOf(100))
                .divide(denominator, 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static double rate(long numerator, long denominator) {
        if (denominator <= 0 || numerator <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(numerator * 100.0 / denominator)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static String normalizeUpper(String s) {
        String clean = blankToNull(s);
        return clean == null ? null : clean.toUpperCase(Locale.ROOT);
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private HouseholdCounts countHouseholdStatuses(Collection<HouseholdObligation> obligations) {
        long total = 0;
        long completed = 0;
        long partial = 0;
        long unpaid = 0;
        for (HouseholdObligation ho : obligations) {
            total++;
            if (ho.due.signum() > 0 && ho.paid.compareTo(ho.due) >= 0) {
                completed++;
            } else if (ho.paid.signum() > 0) {
                partial++;
            } else {
                unpaid++;
            }
        }
        return new HouseholdCounts(total, completed, partial, unpaid);
    }

    private static class HouseholdObligation {
        BigDecimal due = BigDecimal.ZERO;
        BigDecimal paid = BigDecimal.ZERO;

        void add(BigDecimal d, BigDecimal p) {
            this.due = this.due.add(d);
            this.paid = this.paid.add(p);
        }
    }

    private record HouseholdCounts(long total, long completed, long partial, long unpaid) {
        long incomplete() {
            return partial + unpaid;
        }
    }
}
