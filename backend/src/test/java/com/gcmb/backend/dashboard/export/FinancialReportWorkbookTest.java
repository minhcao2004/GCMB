package com.gcmb.backend.dashboard.export;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class FinancialReportWorkbookTest {
    @Test
    void overviewExportsBranchAndChainRecordsWithMarginAndComparison() throws Exception {
        var branch = Map.<String, Object>of("name", "Hoa Bằng, Hà Nội", "billRevenue", 1000,
            "revenue", 1200, "expenses", 900, "profit", 300, "margin", new BigDecimal("25"),
            "comparisonRevenue", 1000, "comparisonMargin", 20);
        var report = Map.<String, Object>of("branches", List.of(branch), "totals", branch,
            "comparisonTotals", Map.of("revenue", 1000, "expenses", 800, "profit", 200, "margin", 20),
            "from", LocalDate.of(2026, 12, 1), "to", LocalDate.of(2026, 12, 31),
            "comparisonFrom", LocalDate.of(2026, 11, 1), "comparisonTo", LocalDate.of(2026, 11, 30));

        String csv = new String(MonthlyPerformanceExport.overviewCsv(report), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF").contains("\"Hoa Bằng, Hà Nội\"", "Toàn phạm vi", "2026-11-01 – 2026-11-30");
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(MonthlyPerformanceExport.overviewXlsx(report)))) {
            var sheet = workbook.getSheet("Tổng hợp");
            assertThat(sheet.getRow(4).getCell(6).getNumericCellValue()).isEqualTo(1200);
            assertThat(sheet.getRow(4).getCell(12).getNumericCellValue()).isEqualTo(0.25);
            assertThat(sheet.getRow(5).getCell(0).getStringCellValue()).isEqualTo("Toàn phạm vi");
            assertThat(sheet.getRow(5).getCell(15).getNumericCellValue()).isEqualTo(200);
            assertThat(sheet.getRow(5).getCell(16).getNumericCellValue()).isEqualTo(0.20);
        }
        assertThat(branch).containsEntry("name", "Hoa Bằng, Hà Nội");
    }

    @Test
    void monthlyWorkbookPreservesSignedLedgerAmountsAndComputesTheirTotal() throws Exception {
        var month = "2026-12";
        var rows = List.of(Map.<String, Object>of("name", "Hoa Bằng", "revenue", 1000, "profit", 600, "margin", 60),
            Map.<String, Object>of("name", "Toàn chuỗi", "revenue", 1000, "profit", 600, "margin", 60));
        var ledger = List.of(Map.<String, Object>of("booking_date", LocalDate.of(2026, 12, 3),
                "branch_name", "Hoa Bằng", "amount_signed", 1000, "payment_method", "CASH",
                "source_reference", "HD-01", "documents", "bill.pdf"),
            Map.<String, Object>of("amount_signed", -400, "item_category", "Lương", "payment_method", "BANK"));

        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(MonthlyPerformanceExport.xlsx(rows, month, "Hoa Bằng", "CLOSED", ledger)))) {
            var detail = wb.getSheet("Chi tiết kế toán");
            assertThat(detail.getRow(4).getCell(16).getStringCellValue()).contains("HD-01", "bill.pdf");
            assertThat(detail.getRow(5).getCell(14).getNumericCellValue()).isEqualTo(-400);
            assertThat(detail.getRow(6).getCell(14).getCellFormula()).isEqualTo("SUM(O5:O6)");
            assertThat(detail.getRow(6).getCell(14).getNumericCellValue()).isEqualTo(600);
            assertThat(wb.getSheet("Tổng hợp").getRow(5).getCell(0).getStringCellValue()).isEqualTo("Toàn chuỗi");
        }
    }

    @Test
    void emptyReportKeepsAnExplicitEmptyStateAndZeroLedgerTotal() throws Exception {
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(
                MonthlyPerformanceExport.xlsx(List.of(), "2026-12", "Toàn chuỗi", "OPEN", List.of())))) {
            assertThat(wb.getSheet("Tổng hợp").getRow(4).getCell(0).getStringCellValue()).contains("Chưa có dữ liệu");
            var detail = wb.getSheet("Chi tiết kế toán");
            assertThat(detail.getRow(4).getCell(0).getStringCellValue()).contains("Chưa có giao dịch");
            assertThat(detail.getRow(5).getCell(14).getNumericCellValue()).isZero();
        }
    }
}
