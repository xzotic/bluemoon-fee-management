package com.bluemoon.statistics.service;

import com.bluemoon.statistics.dto.StatisticsDtos.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
public class ReportExportService {

    private static final DateTimeFormatter TS_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final Map<String, String> STATUS_LABELS = Map.of(
            "PAID", "Đã thanh toán",
            "PARTIAL", "Thanh toán một phần",
            "UNPAID", "Chưa thanh toán"
    );

    private final StatisticsService statisticsService;

    public ReportExportService(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    public byte[] exportExcel(StatisticsFilter filter, String sortBy, String sortDir) {
        OverviewResponse overview = statisticsService.getOverview(filter);
        List<DetailReportRow> rows = statisticsService.getAllDetailRows(filter, sortBy, sortDir);
        List<CategoryStatItem> categories = statisticsService.getCategoryStats(filter);
        String feeItemName = resolveFeeItemName(filter);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Báo cáo thu phí");

            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);

            Font boldFont = workbook.createFont();
            boldFont.setBold(true);

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            CellStyle titleStyle = workbook.createCellStyle();
            titleStyle.setFont(titleFont);

            CellStyle boldStyle = workbook.createCellStyle();
            boldStyle.setFont(boldFont);

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            setThinBorders(headerStyle);

            DataFormat df = workbook.createDataFormat();
            CellStyle moneyStyle = workbook.createCellStyle();
            moneyStyle.setDataFormat(df.getFormat("#,##0"));
            moneyStyle.setAlignment(HorizontalAlignment.RIGHT);
            setThinBorders(moneyStyle);

            CellStyle textCellStyle = workbook.createCellStyle();
            setThinBorders(textCellStyle);

            CellStyle centerCellStyle = workbook.createCellStyle();
            centerCellStyle.setAlignment(HorizontalAlignment.CENTER);
            setThinBorders(centerCellStyle);

            int rowIdx = 0;

            Row r0 = sheet.createRow(rowIdx++);
            Cell c0 = r0.createCell(0);
            c0.setCellValue("BÁO CÁO THỐNG KÊ THU PHÍ CHUNG CƯ BLUEMOON");
            c0.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 10));

            Row r1 = sheet.createRow(rowIdx++);
            r1.createCell(0).setCellValue("Thời gian xuất: " + LocalDateTime.now().format(TS_FORMAT));
            r1.createCell(4).setCellValue("Chế độ thời gian: " + dateModeLabel(filter.effectiveDateMode()));

            Row r2 = sheet.createRow(rowIdx++);
            r2.createCell(0).setCellValue("Kỳ lọc: " + describePeriodFilter(filter));
            r2.createCell(4).setCellValue("Loại phí: " + (filter.category() != null && !filter.category().isBlank()
                    ? StatisticsService.categoryLabel(filter.category()) : "Tất cả"));
            r2.createCell(7).setCellValue("Khoản/Đợt thu: " + feeItemName);

            rowIdx++; // dòng trống

            Row kpiHeader = sheet.createRow(rowIdx++);
            Cell kh = kpiHeader.createCell(0);
            kh.setCellValue("CHỈ SỐ TỔNG HỢP");
            kh.setCellStyle(boldStyle);

            rowIdx = writeKpiRow(sheet, rowIdx, "Tổng phải thu (bắt buộc)", overview.totalDue(), moneyStyle, boldStyle);
            rowIdx = writeKpiRow(sheet, rowIdx, "Tổng đã thu (bắt buộc)", overview.totalCollected(), moneyStyle, boldStyle);
            rowIdx = writeKpiRow(sheet, rowIdx, "Còn phải thu (bắt buộc)", overview.totalRemaining(), moneyStyle, boldStyle);

            Row rateRow = sheet.createRow(rowIdx++);
            Cell rl = rateRow.createCell(0);
            rl.setCellValue("Tỷ lệ thu phí (%)");
            rl.setCellStyle(boldStyle);
            rateRow.createCell(1).setCellValue(overview.collectionRate() + "%");

            rowIdx = writeKpiRow(sheet, rowIdx, "Tổng đóng góp tự nguyện", overview.voluntaryCollected(), moneyStyle, boldStyle);
            rowIdx = writeKpiRow(sheet, rowIdx, "Tổng thực thu toàn chung cư", overview.totalCollectedAll(), moneyStyle, boldStyle);

            Row hhRow = sheet.createRow(rowIdx++);
            Cell hl = hhRow.createCell(0);
            hl.setCellValue("Tình hình hộ phải đóng");
            hl.setCellStyle(boldStyle);
            hhRow.createCell(1).setCellValue(String.format(
                    "Tổng: %d | Hoàn thành: %d (%.2f%%) | Đóng 1 phần: %d | Chưa đóng: %d | Đóng góp tự nguyện: %d hộ",
                    overview.totalHouseholds(),
                    overview.completedHouseholds(),
                    overview.householdCompletionRate(),
                    overview.partialHouseholds(),
                    overview.unpaidHouseholds(),
                    overview.voluntaryParticipatingHouseholds()
            ));

            rowIdx++; // dòng trống

            String[] headers = {
                    "STT", "Mã căn hộ", "Chủ hộ", "Tên khoản thu", "Loại khoản thu",
                    "Kỳ / Đợt thu", "Phải đóng (VNĐ)", "Đã đóng (VNĐ)", "Còn thiếu (VNĐ)",
                    "Trạng thái", "Ngày GD gần nhất"
            };
            Row headerRow = sheet.createRow(rowIdx++);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int stt = 1;
            for (DetailReportRow d : rows) {
                Row row = sheet.createRow(rowIdx++);
                Cell cStt = row.createCell(0);
                cStt.setCellValue(stt++);
                cStt.setCellStyle(centerCellStyle);

                createTextCell(row, 1, d.roomCode(), textCellStyle);
                createTextCell(row, 2, d.headOfHousehold(), textCellStyle);
                createTextCell(row, 3, d.feeItemName(), textCellStyle);
                createTextCell(row, 4, d.categoryLabel(), textCellStyle);
                createTextCell(row, 5, d.periodLabel(), centerCellStyle);

                if (d.amountDue() != null) {
                    createMoneyCell(row, 6, d.amountDue(), moneyStyle);
                } else {
                    createTextCell(row, 6, "Tự nguyện", centerCellStyle);
                }
                createMoneyCell(row, 7, d.amountPaid(), moneyStyle);
                if ("VOLUNTARY".equalsIgnoreCase(d.billingType())) {
                    createTextCell(row, 8, "—", centerCellStyle);
                } else {
                    createMoneyCell(row, 8, d.amountRemaining(), moneyStyle);
                }
                createTextCell(row, 9, statusLabel(d), textCellStyle);
                createTextCell(row, 10, d.lastPaidAt() != null ? d.lastPaidAt().format(TS_FORMAT) : "—", centerCellStyle);
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                int current = sheet.getColumnWidth(i);
                sheet.setColumnWidth(i, Math.min(current + 800, 12000));
            }

            // Sheet 2: tổng hợp theo loại phí
            Sheet catSheet = workbook.createSheet("Theo loại phí");
            String[] catHeaders = {
                    "Loại phí", "Hình thức", "Số khoản thu", "Phải thu (VNĐ)",
                    "Đã thu (VNĐ)", "Còn thiếu (VNĐ)", "Tỷ lệ thu (%)", "Số hộ tham gia / hoàn thành"
            };
            Row chRow = catSheet.createRow(0);
            for (int i = 0; i < catHeaders.length; i++) {
                Cell cell = chRow.createCell(i);
                cell.setCellValue(catHeaders[i]);
                cell.setCellStyle(headerStyle);
            }
            int catIdx = 1;
            for (CategoryStatItem cat : categories) {
                Row r = catSheet.createRow(catIdx++);
                createTextCell(r, 0, cat.categoryLabel(), textCellStyle);
                createTextCell(r, 1, cat.mandatory() ? "Bắt buộc" : "Tự nguyện", centerCellStyle);
                createTextCell(r, 2, String.valueOf(cat.feeItemCount()), centerCellStyle);
                if (cat.mandatory() && cat.totalDue() != null) {
                    createMoneyCell(r, 3, cat.totalDue(), moneyStyle);
                } else {
                    createTextCell(r, 3, "Không bắt buộc", centerCellStyle);
                }
                createMoneyCell(r, 4, cat.totalCollected(), moneyStyle);
                if (cat.mandatory() && cat.totalRemaining() != null) {
                    createMoneyCell(r, 5, cat.totalRemaining(), moneyStyle);
                } else {
                    createTextCell(r, 5, "—", centerCellStyle);
                }
                createTextCell(r, 6, cat.mandatory() ? (cat.collectionRate() + "%") : "—", centerCellStyle);
                createTextCell(r, 7, cat.mandatory()
                        ? (cat.completedHouseholds() + " hoàn thành / " + cat.incompleteHouseholds() + " chưa xong")
                        : (cat.participatingHouseholds() + " hộ tham gia"), textCellStyle);
            }
            for (int i = 0; i < catHeaders.length; i++) {
                catSheet.autoSizeColumn(i);
                catSheet.setColumnWidth(i, Math.min(catSheet.getColumnWidth(i) + 800, 12000));
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không thể tạo file Excel báo cáo", e);
        }
    }

    public byte[] exportCsv(StatisticsFilter filter, String sortBy, String sortDir) {
        OverviewResponse overview = statisticsService.getOverview(filter);
        List<DetailReportRow> rows = statisticsService.getAllDetailRows(filter, sortBy, sortDir);
        String feeItemName = resolveFeeItemName(filter);

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // BOM UTF-8 để Excel hiện đúng tiếng Việt
        appendCsvRow(sb, List.of("BÁO CÁO THỐNG KÊ THU PHÍ CHUNG CƯ BLUEMOON"));
        appendCsvRow(sb, List.of("Thời gian xuất", LocalDateTime.now().format(TS_FORMAT), "Chế độ thời gian", dateModeLabel(filter.effectiveDateMode())));
        appendCsvRow(sb, List.of("Kỳ lọc", describePeriodFilter(filter), "Loại phí",
                filter.category() != null && !filter.category().isBlank() ? StatisticsService.categoryLabel(filter.category()) : "Tất cả",
                "Khoản/Đợt thu", feeItemName));
        appendCsvRow(sb, List.of());
        appendCsvRow(sb, List.of("CHỈ SỐ TỔNG HỢP", "GIÁ TRỊ"));
        appendCsvRow(sb, List.of("Tổng phải thu (bắt buộc)", formatMoney(overview.totalDue())));
        appendCsvRow(sb, List.of("Tổng đã thu (bắt buộc)", formatMoney(overview.totalCollected())));
        appendCsvRow(sb, List.of("Còn phải thu (bắt buộc)", formatMoney(overview.totalRemaining())));
        appendCsvRow(sb, List.of("Tỷ lệ thu phí (%)", overview.collectionRate() + "%"));
        appendCsvRow(sb, List.of("Tổng đóng góp tự nguyện", formatMoney(overview.voluntaryCollected())));
        appendCsvRow(sb, List.of("Tổng thực thu toàn chung cư", formatMoney(overview.totalCollectedAll())));
        appendCsvRow(sb, List.of("Số hộ hoàn thành / tổng phải đóng",
                overview.completedHouseholds() + "/" + overview.totalHouseholds() + " (" + overview.householdCompletionRate() + "%)"));
        appendCsvRow(sb, List.of());

        appendCsvRow(sb, List.of(
                "STT", "Mã căn hộ", "Chủ hộ", "Tên khoản thu", "Loại khoản thu",
                "Kỳ / Đợt thu", "Phải đóng (VNĐ)", "Đã đóng (VNĐ)", "Còn thiếu (VNĐ)",
                "Trạng thái", "Ngày giao dịch gần nhất"
        ));

        int stt = 1;
        for (DetailReportRow d : rows) {
            appendCsvRow(sb, List.of(
                    String.valueOf(stt++),
                    nullToEmpty(d.roomCode()),
                    nullToEmpty(d.headOfHousehold()),
                    nullToEmpty(d.feeItemName()),
                    nullToEmpty(d.categoryLabel()),
                    nullToEmpty(d.periodLabel()),
                    d.amountDue() != null ? formatMoney(d.amountDue()) : "Tự nguyện",
                    formatMoney(d.amountPaid()),
                    "VOLUNTARY".equalsIgnoreCase(d.billingType()) ? "—" : formatMoney(d.amountRemaining()),
                    statusLabel(d),
                    d.lastPaidAt() != null ? d.lastPaidAt().format(TS_FORMAT) : "—"
            ));
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public String buildFilename(StatisticsFilter filter, String extension) {
        StringBuilder name = new StringBuilder("bluemoon-bao-cao-thu-phi");
        if (filter.year() != null) {
            name.append("-").append(filter.year());
            if (filter.month() != null) {
                name.append(String.format("-%02d", filter.month()));
            }
        } else if (filter.fromDate() != null || filter.toDate() != null) {
            name.append("-").append(filter.fromDate() != null ? filter.fromDate() : "start")
                    .append("_").append(filter.toDate() != null ? filter.toDate() : "end");
        }
        if (filter.category() != null && !filter.category().isBlank()) {
            name.append("-").append(filter.category().trim().toLowerCase());
        }
        return name.append(".").append(extension).toString();
    }

    private String resolveFeeItemName(StatisticsFilter filter) {
        if (filter.feeItemId() == null) {
            return "Tất cả";
        }
        return statisticsService.getFilterOptions().feeItems().stream()
                .filter(f -> f.id().equals(filter.feeItemId()))
                .map(FeeItemOption::name)
                .findFirst()
                .orElse("#" + filter.feeItemId());
    }

    private static String describePeriodFilter(StatisticsFilter filter) {
        if (filter.year() != null && filter.month() != null) {
            return String.format("Tháng %02d/%d", filter.month(), filter.year());
        }
        if (filter.year() != null) {
            return "Năm " + filter.year();
        }
        if (filter.month() != null) {
            return "Tháng " + filter.month();
        }
        if (filter.fromDate() != null || filter.toDate() != null) {
            return (filter.fromDate() != null ? filter.fromDate() : "...") + " đến "
                    + (filter.toDate() != null ? filter.toDate() : "...");
        }
        return "Toàn bộ thời gian";
    }

    private static String dateModeLabel(DateMode mode) {
        return mode == DateMode.PAYMENT_DATE ? "Theo ngày thực tế nhận tiền" : "Theo kỳ phát sinh khoản thu";
    }

    private static String statusLabel(DetailReportRow d) {
        if ("VOLUNTARY".equalsIgnoreCase(d.billingType()) && "PAID".equalsIgnoreCase(d.status())) {
            return "Đã đóng góp";
        }
        return STATUS_LABELS.getOrDefault(d.status(), d.status());
    }

    private static String formatMoney(BigDecimal val) {
        BigDecimal safe = val != null ? val : BigDecimal.ZERO;
        return String.format("%,.0f VNĐ", safe);
    }

    private static int writeKpiRow(Sheet sheet, int rowIdx, String label, BigDecimal amount, CellStyle moneyStyle, CellStyle boldStyle) {
        Row row = sheet.createRow(rowIdx);
        Cell l = row.createCell(0);
        l.setCellValue(label);
        l.setCellStyle(boldStyle);
        Cell v = row.createCell(1);
        v.setCellValue(amount != null ? amount.doubleValue() : 0.0);
        v.setCellStyle(moneyStyle);
        return rowIdx + 1;
    }

    private static void createTextCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value : "");
        cell.setCellStyle(style);
    }

    private static void createMoneyCell(Row row, int col, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value.doubleValue() : 0.0);
        cell.setCellStyle(style);
    }

    private static void setThinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private static void appendCsvRow(StringBuilder sb, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(escapeCsv(cells.get(i)));
        }
        sb.append("\r\n");
    }

    private static String escapeCsv(String v) {
        if (v == null) return "";
        // Không để Excel chạy nội dung ô như =CMD(...) thành công thức
        if (v.matches("(?s)^[=+@\\t\\r].*") || v.matches("(?s)^-(?!\\d).*")) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static String nullToEmpty(String s) {
        return s != null ? s : "";
    }
}
