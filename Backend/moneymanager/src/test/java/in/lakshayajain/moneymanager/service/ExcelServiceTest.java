package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.ExpenseDTO;
import in.lakshayajain.moneymanager.dto.IncomeDTO;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcelServiceTest {

    private final ExcelService excelService = new ExcelService();

    @Test
    void writeFullReportToExcel_listsIncomeAndExpensesOnOneSheetNewestFirst() throws Exception {
        List<IncomeDTO> incomes = List.of(
                IncomeDTO.builder()
                        .name("Salary")
                        .categoryId(1L)
                        .categoryName("Job")
                        .amount(new BigDecimal("5000.00"))
                        .date(LocalDateTime.of(2026, 2, 1, 9, 0))
                        .build()
        );
        List<ExpenseDTO> expenses = List.of(
                ExpenseDTO.builder()
                        .name("Rent")
                        .categoryId(2L)
                        .categoryName("Housing")
                        .amount(new BigDecimal("1500.00"))
                        .date(LocalDateTime.of(2026, 2, 5, 8, 30))
                        .build()
        );

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(output, incomes, expenses);

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            assertEquals(1, workbook.getNumberOfSheets());
            Sheet sheet = workbook.getSheet("All Transactions");
            // header, two entries, then all income, all expense and overall balance after an empty row
            assertEquals(6, sheet.getPhysicalNumberOfRows());
            assertEquals("Overall balance", sheet.getRow(6).getCell(3).getStringCellValue());
            assertEquals(3500.0, sheet.getRow(6).getCell(4).getNumericCellValue());
            // newest first
            assertEquals("Expense", sheet.getRow(1).getCell(1).getStringCellValue());
            assertEquals("Rent", sheet.getRow(1).getCell(2).getStringCellValue());
            assertEquals("Income", sheet.getRow(2).getCell(1).getStringCellValue());
            assertEquals("Salary", sheet.getRow(2).getCell(2).getStringCellValue());
        }
    }

    @Test
    void writeFullReportToExcel_writesOnlyTheHeaderWhenListsAreEmpty() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(output, List.of(), List.of());

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            assertEquals(1, workbook.getNumberOfSheets());
            assertEquals(1, workbook.getSheet("All Transactions").getPhysicalNumberOfRows());
        }
    }

    @Test
    void amountsAreRupeesGroupedTheIndianWayAndTotalled() throws Exception {
        List<ExpenseDTO> expenses = java.util.stream.Stream.of("500", "1250000", "12500000")
                .map(amount -> ExpenseDTO.builder().name("x").categoryName("y").amount(new BigDecimal(amount))
                        .date(LocalDateTime.of(2026, 2, 5, 8, 30)).build())
                .toList();

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeExpensesToExcel(output, expenses);

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            Sheet sheet = workbook.getSheet("Expenses");
            DataFormatter shown = new DataFormatter();
            assertEquals("\u20b9500.00", shown.formatCellValue(sheet.getRow(1).getCell(3)));
            assertEquals("\u20b912,50,000.00", shown.formatCellValue(sheet.getRow(2).getCell(3)));
            assertEquals("\u20b91,25,00,000.00", shown.formatCellValue(sheet.getRow(3).getCell(3)));
            assertEquals("Total", sheet.getRow(5).getCell(2).getStringCellValue());
            assertEquals(13750500.0, sheet.getRow(5).getCell(3).getNumericCellValue());
        }
    }

    @Test
    void totalsAreRoundedAndTheirLabelsFit() throws Exception {
        LocalDateTime date = LocalDateTime.of(2026, 2, 5, 8, 30);
        List<IncomeDTO> incomes = List.of(IncomeDTO.builder().name("a").amount(new BigDecimal("0.30")).date(date).build());
        List<ExpenseDTO> expenses = java.util.stream.Stream.of("0.10", "0.20")
                .map(amount -> ExpenseDTO.builder().name("b").amount(new BigDecimal(amount)).date(date).build())
                .toList();

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(output, incomes, expenses);

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            Sheet sheet = workbook.getSheet("All Transactions");
            // a zero balance must not be a tiny negative number, shown as -0.00
            assertEquals("0.0", String.valueOf(sheet.getRow(7).getCell(4).getNumericCellValue()));
            assertTrue(sheet.getColumnWidth(3) >= 14 * 256);
        }
    }
}
