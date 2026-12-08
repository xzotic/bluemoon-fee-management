package com.bluemoon.statistics.service;

import com.bluemoon.fee.entity.FeeCollection;
import com.bluemoon.fee.entity.FeeItem;
import com.bluemoon.fee.entity.FeePayment;
import com.bluemoon.resident.entity.Apartment;
import com.bluemoon.resident.entity.Household;
import com.bluemoon.statistics.dto.StatisticsDtos.DateMode;
import com.bluemoon.statistics.dto.StatisticsDtos.StatisticsFilter;
import com.bluemoon.statistics.repository.StatisticsRepository;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportExportServiceTest {

    @Test
    void exportExcelAndCsvContainSummaryAndFilteredDetailRows() throws Exception {
        StatisticsRepository repo = mock(StatisticsRepository.class);
        StatisticsService statsService = new StatisticsService(repo);
        ReportExportService exportService = new ReportExportService(statsService);

        Apartment apt = new Apartment();
        apt.setRoomCode("P0501");
        apt.setFloorNumber(5);
        apt.setAreaM2(new BigDecimal("75.00"));
        Household h = new Household();
        h.setApartment(apt);
        h.setHeadOfHousehold("Le Minh Cuong");
        ReflectionTestUtils.setField(h, "id", 1L);

        FeeItem f = new FeeItem();
        f.setName("Phí dịch vụ tháng 11/2026");
        f.setCategory("SERVICE");
        f.setBillingType("MANDATORY_AREA");
        f.setUnitPrice(new BigDecimal("10000"));
        f.setBillingCycle("2026-11");
        f.setDueDate(LocalDate.of(2026, 11, 30));
        ReflectionTestUtils.setField(f, "id", 1L);

        FeeCollection c = new FeeCollection();
        c.setFeeItem(f);
        c.setHousehold(h);
        c.setAmountDue(new BigDecimal("750000"));
        c.setAmountPaid(new BigDecimal("750000"));
        c.setStatus("PAID");
        c.setPaidAt(LocalDateTime.of(2026, 11, 10, 9, 30));
        ReflectionTestUtils.setField(c, "id", 10L);

        FeePayment p = new FeePayment();
        p.setCollection(c);
        p.setAmount(new BigDecimal("750000"));
        p.setPaidAt(LocalDateTime.of(2026, 11, 10, 9, 30));
        ReflectionTestUtils.setField(p, "id", 100L);

        when(repo.findAllFeeItems()).thenReturn(List.of(f));
        when(repo.findAllCollectionsWithDetails()).thenReturn(List.of(c));
        when(repo.findAllPaymentsWithDetails()).thenReturn(List.of(p));

        StatisticsFilter filter = new StatisticsFilter(2026, 11, null, null, null, null, null, null, DateMode.BILLING_PERIOD);

        byte[] xlsx = exportService.exportExcel(filter, "roomCode", "asc");
        assertTrue(xlsx.length > 0);
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertEquals(2, wb.getNumberOfSheets());
            Sheet main = wb.getSheetAt(0);
            assertEquals("BÁO CÁO THỐNG KÊ THU PHÍ CHUNG CƯ BLUEMOON", main.getRow(0).getCell(0).getStringCellValue());
            boolean foundRoom = false;
            for (int i = 0; i <= main.getLastRowNum(); i++) {
                var row = main.getRow(i);
                if (row != null && row.getCell(1) != null
                        && row.getCell(1).getCellType() == CellType.STRING
                        && "P0501".equals(row.getCell(1).getStringCellValue())) {
                    foundRoom = true;
                    assertEquals("Le Minh Cuong", row.getCell(2).getStringCellValue());
                    assertEquals(750000.0, row.getCell(6).getNumericCellValue());
                }
            }
            assertTrue(foundRoom, "Detail row for P0501 should appear in Excel export");
        }

        byte[] csvBytes = exportService.exportCsv(filter, "roomCode", "asc");
        String csv = new String(csvBytes, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("BÁO CÁO THỐNG KÊ THU PHÍ CHUNG CƯ BLUEMOON"));
        assertTrue(csv.contains("P0501"));
        assertTrue(csv.contains("Le Minh Cuong"));
        assertEquals("bluemoon-bao-cao-thu-phi-2026-11.xlsx", exportService.buildFilename(filter, "xlsx"));
    }
}
