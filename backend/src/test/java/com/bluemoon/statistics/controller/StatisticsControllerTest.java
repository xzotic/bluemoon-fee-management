package com.bluemoon.statistics.controller;

import com.bluemoon.common.GlobalExceptionHandler;
import com.bluemoon.statistics.dto.StatisticsDtos.*;
import com.bluemoon.statistics.service.ReportExportService;
import com.bluemoon.statistics.service.StatisticsService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StatisticsControllerTest {

    private final StatisticsService statisticsService = mock(StatisticsService.class);
    private final ReportExportService reportExportService = mock(ReportExportService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new StatisticsController(statisticsService, reportExportService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void overviewAndExportEndpointsReturnExpectedStatusAndHeaders() throws Exception {
        when(statisticsService.getOverview(any())).thenReturn(new OverviewResponse(
                new BigDecimal("1000000"),
                new BigDecimal("750000"),
                new BigDecimal("250000"),
                75.0,
                new BigDecimal("200000"),
                new BigDecimal("950000"),
                2, 1, 1, 0, 1, 50.0, 1, 2, "BILLING_PERIOD", false
        ));

        mockMvc.perform(get("/api/v1/statistics/overview")
                        .param("year", "2026")
                        .param("month", "11")
                        .param("dateMode", "BILLING_PERIOD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDue").value(1000000))
                .andExpect(jsonPath("$.totalCollected").value(750000))
                .andExpect(jsonPath("$.collectionRate").value(75.0));

        when(reportExportService.exportExcel(any(), eq("roomCode"), eq("asc")))
                .thenReturn(new byte[]{1, 2, 3});
        when(reportExportService.buildFilename(any(), eq("xlsx")))
                .thenReturn("bluemoon-bao-cao-thu-phi-2026-11.xlsx");

        mockMvc.perform(get("/api/v1/statistics/export/excel")
                        .param("year", "2026")
                        .param("month", "11"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.containsString("bluemoon-bao-cao-thu-phi-2026-11.xlsx")));

        when(statisticsService.getDetails(any(), eq(0), eq(10), eq("roomCode"), eq("asc")))
                .thenReturn(new DetailPageResponse(List.of(), 0, 10, 0, 0,
                        new DetailSummary(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)));

        mockMvc.perform(get("/api/v1/statistics/details"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10));
    }
}
