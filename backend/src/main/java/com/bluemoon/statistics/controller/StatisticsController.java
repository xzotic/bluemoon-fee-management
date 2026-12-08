package com.bluemoon.statistics.controller;

import com.bluemoon.statistics.dto.StatisticsDtos.*;
import com.bluemoon.statistics.service.ReportExportService;
import com.bluemoon.statistics.service.StatisticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * Read-only statistics and reporting endpoints under /api/v1/statistics.
 * Accessible to any authenticated BQT user (configured via SecurityConfig).
 */
@RestController
@RequestMapping("/api/v1/statistics")
public class StatisticsController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final StatisticsService statisticsService;
    private final ReportExportService reportExportService;

    public StatisticsController(StatisticsService statisticsService, ReportExportService reportExportService) {
        this.statisticsService = statisticsService;
        this.reportExportService = reportExportService;
    }

    @GetMapping("/filters")
    public ResponseEntity<FilterOptionsResponse> filters() {
        return ResponseEntity.ok(statisticsService.getFilterOptions());
    }

    @GetMapping("/overview")
    public ResponseEntity<OverviewResponse> overview(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) DateMode dateMode) {
        return ResponseEntity.ok(statisticsService.getOverview(
                new StatisticsFilter(year, month, fromDate, toDate, category, feeItemId, status, keyword, dateMode)));
    }

    @GetMapping("/monthly")
    public ResponseEntity<List<MonthlyStatItem>> monthly(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) DateMode dateMode) {
        return ResponseEntity.ok(statisticsService.getMonthlyStats(
                new StatisticsFilter(year, month, fromDate, toDate, category, feeItemId, null, keyword, dateMode)));
    }

    @GetMapping("/by-category")
    public ResponseEntity<List<CategoryStatItem>> byCategory(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) DateMode dateMode) {
        return ResponseEntity.ok(statisticsService.getCategoryStats(
                new StatisticsFilter(year, month, fromDate, toDate, category, feeItemId, null, keyword, dateMode)));
    }

    @GetMapping("/voluntary-campaigns")
    public ResponseEntity<List<VoluntaryCampaignSummary>> voluntaryCampaigns(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) DateMode dateMode) {
        return ResponseEntity.ok(statisticsService.getVoluntaryCampaigns(
                new StatisticsFilter(year, month, fromDate, toDate, null, feeItemId, null, null, dateMode)));
    }

    @GetMapping("/voluntary-campaigns/{feeItemId}")
    public ResponseEntity<VoluntaryCampaignDetail> voluntaryCampaignDetail(
            @PathVariable Long feeItemId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) DateMode dateMode) {
        return ResponseEntity.ok(statisticsService.getVoluntaryCampaignDetail(
                feeItemId,
                new StatisticsFilter(year, month, fromDate, toDate, null, feeItemId, null, null, dateMode)));
    }

    @GetMapping("/details")
    public ResponseEntity<DetailPageResponse> details(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) DateMode dateMode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "roomCode") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(statisticsService.getDetails(
                new StatisticsFilter(year, month, fromDate, toDate, category, feeItemId, status, keyword, dateMode),
                page, size, sortBy, sortDir));
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) DateMode dateMode,
            @RequestParam(defaultValue = "roomCode") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        StatisticsFilter filter = new StatisticsFilter(year, month, fromDate, toDate, category, feeItemId, status, keyword, dateMode);
        byte[] content = reportExportService.exportExcel(filter, sortBy, sortDir);
        String filename = reportExportService.buildFilename(filter, "xlsx");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(XLSX_MEDIA_TYPE);
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(content);
    }

    @GetMapping("/export/csv")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long feeItemId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) DateMode dateMode,
            @RequestParam(defaultValue = "roomCode") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        StatisticsFilter filter = new StatisticsFilter(year, month, fromDate, toDate, category, feeItemId, status, keyword, dateMode);
        byte[] content = reportExportService.exportCsv(filter, sortBy, sortDir);
        String filename = reportExportService.buildFilename(filter, "csv");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(content);
    }
}
