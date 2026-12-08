package com.bluemoon.statistics.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class StatisticsDtos {

    public enum DateMode {
        BILLING_PERIOD,
        PAYMENT_DATE
    }

    public record StatisticsFilter(
            Integer year,
            Integer month,
            LocalDate fromDate,
            LocalDate toDate,
            String category,
            Long feeItemId,
            String status,
            String keyword,
            DateMode dateMode
    ) {
        public DateMode effectiveDateMode() {
            return dateMode != null ? dateMode : DateMode.BILLING_PERIOD;
        }
    }

    public record OverviewResponse(
            BigDecimal totalDue,
            BigDecimal totalCollected,
            BigDecimal totalRemaining,
            double collectionRate,
            BigDecimal voluntaryCollected,
            BigDecimal totalCollectedAll,
            long totalHouseholds,
            long completedHouseholds,
            long partialHouseholds,
            long unpaidHouseholds,
            long incompleteHouseholds,
            double householdCompletionRate,
            long voluntaryParticipatingHouseholds,
            long paymentCount,
            String dateMode,
            boolean voluntaryOnlyScope
    ) {}

    public record MonthlyStatItem(
            String period,
            int year,
            int month,
            BigDecimal totalDue,
            BigDecimal totalCollected,
            BigDecimal voluntaryCollected,
            BigDecimal totalCollectedAll,
            BigDecimal totalRemaining,
            double collectionRate,
            long totalHouseholds,
            long completedHouseholds,
            long partialHouseholds,
            long unpaidHouseholds,
            long incompleteHouseholds
    ) {}

    public record CategoryStatItem(
            String category,
            String categoryLabel,
            String billingType,
            boolean mandatory,
            long feeItemCount,
            long collectionCount,
            BigDecimal totalDue,
            BigDecimal totalCollected,
            BigDecimal totalRemaining,
            double collectionRate,
            long participatingHouseholds,
            long completedHouseholds,
            long incompleteHouseholds,
            long paymentCount
    ) {}

    public record VoluntaryCampaignSummary(
            Long feeItemId,
            String name,
            String billingCycle,
            String description,
            LocalDate startDate,
            LocalDate endDate,
            long participatingHouseholds,
            BigDecimal totalCollected,
            long contributionCount
    ) {}

    public record VoluntaryContributorRow(
            Long householdId,
            String roomCode,
            String headOfHousehold,
            String phone,
            BigDecimal totalContributed,
            long paymentCount,
            LocalDateTime lastPaidAt,
            String notes
    ) {}

    public record VoluntaryCampaignDetail(
            VoluntaryCampaignSummary summary,
            List<VoluntaryContributorRow> contributors
    ) {}

    public record DetailReportRow(
            Long collectionId,
            Long feeItemId,
            String roomCode,
            String headOfHousehold,
            String feeItemName,
            String category,
            String categoryLabel,
            String billingType,
            String periodLabel,
            BigDecimal amountDue,
            BigDecimal amountPaid,
            BigDecimal amountRemaining,
            String status,
            LocalDateTime lastPaidAt,
            long paymentCount
    ) {}

    public record DetailSummary(
            BigDecimal totalDue,
            BigDecimal totalPaid,
            BigDecimal totalRemaining,
            BigDecimal voluntaryCollected
    ) {}

    public record DetailPageResponse(
            List<DetailReportRow> items,
            int page,
            int size,
            long totalElements,
            int totalPages,
            DetailSummary summary
    ) {}

    public record FeeItemOption(
            Long id,
            String name,
            String category,
            String billingType,
            String billingCycle,
            LocalDate dueDate
    ) {}

    public record CategoryOption(
            String code,
            String label,
            boolean mandatory
    ) {}

    public record FilterOptionsResponse(
            List<Integer> years,
            List<CategoryOption> categories,
            List<FeeItemOption> feeItems
    ) {}
}
