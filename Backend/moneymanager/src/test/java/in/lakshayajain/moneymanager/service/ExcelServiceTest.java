package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.TransactionType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFShape;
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
        List<TransactionDTO> incomes = List.of(
                TransactionDTO.builder().type(TransactionType.INCOME)
                        .name("Salary")
                        .categoryId(1L)
                        .categoryName("Job")
                        .amount(new BigDecimal("5000.00"))
                        .date(LocalDateTime.of(2026, 2, 1, 9, 0))
                        .build()
        );
        List<TransactionDTO> expenses = List.of(
                TransactionDTO.builder().type(TransactionType.EXPENSE)
                        .name("Rent")
                        .categoryId(2L)
                        .categoryName("Housing")
                        .amount(new BigDecimal("1500.00"))
                        .date(LocalDateTime.of(2026, 2, 5, 8, 30))
                        .build()
        );

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(output, java.util.stream.Stream.concat(incomes.stream(), expenses.stream()).toList());

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            assertEquals(1, workbook.getNumberOfSheets());
            Sheet sheet = workbook.getSheet("All Transactions");
            // stamp row, header, two entries, then all income, all expense and overall balance after an empty row
            assertEquals(7, sheet.getPhysicalNumberOfRows());
            assertEquals("S.No", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("Income less expense", sheet.getRow(7).getCell(3).getStringCellValue());
            assertEquals(3500.0, sheet.getRow(7).getCell(4).getNumericCellValue());
            // newest first
            assertEquals("Expense", sheet.getRow(2).getCell(1).getStringCellValue());
            assertEquals("Rent", sheet.getRow(2).getCell(2).getStringCellValue());
            assertEquals("Income", sheet.getRow(3).getCell(1).getStringCellValue());
            assertEquals("Salary", sheet.getRow(3).getCell(2).getStringCellValue());
        }
    }

    @Test
    void writeFullReportToExcel_writesOnlyTheStampAndHeaderWhenListsAreEmpty() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(output, List.of());

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            assertEquals(1, workbook.getNumberOfSheets());
            assertEquals(2, workbook.getSheet("All Transactions").getPhysicalNumberOfRows());
        }
    }

    @Test
    void datesExcelCannotHoldAreWrittenAsText() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeExpensesToExcel(output, List.of(TransactionDTO.builder().type(TransactionType.EXPENSE).name("Old").categoryName("y")
                .amount(new BigDecimal("1")).date(LocalDateTime.of(1899, 5, 5, 10, 0)).build()));

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            assertEquals("05 May 1899", workbook.getSheet("Expenses").getRow(2).getCell(4).getStringCellValue());
        }
    }

    @Test
    void amountsAreRupeesGroupedTheIndianWayAndTotalled() throws Exception {
        List<TransactionDTO> expenses = java.util.stream.Stream.of("500", "1250000", "12500000")
                .map(amount -> TransactionDTO.builder().type(TransactionType.EXPENSE).name("x").categoryName("y").amount(new BigDecimal(amount))
                        .date(LocalDateTime.of(2026, 2, 5, 8, 30)).build())
                .toList();

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeExpensesToExcel(output, expenses);

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            Sheet sheet = workbook.getSheet("Expenses");
            DataFormatter shown = new DataFormatter();
            assertEquals("\u20b9500.00", shown.formatCellValue(sheet.getRow(2).getCell(3)));
            assertEquals("\u20b912,50,000.00", shown.formatCellValue(sheet.getRow(3).getCell(3)));
            assertEquals("\u20b91,25,00,000.00", shown.formatCellValue(sheet.getRow(4).getCell(3)));
            assertEquals("Total", sheet.getRow(6).getCell(2).getStringCellValue());
            // the first and last entry are both inside the added range
            assertEquals("ROUND(SUBTOTAL(109,D3:D5),2)", sheet.getRow(6).getCell(3).getCellFormula());
            assertEquals(13750500.0, sheet.getRow(6).getCell(3).getNumericCellValue());
        }
    }

    @Test
    void everyReportCarriesTheStampAboveItsColumnHeadings() throws Exception {
        ByteArrayOutputStream income = new ByteArrayOutputStream();
        excelService.writeIncomesToExcel(income, List.of());
        ByteArrayOutputStream expense = new ByteArrayOutputStream();
        excelService.writeExpensesToExcel(expense, List.of());
        ByteArrayOutputStream full = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(full, List.of());

        for (ByteArrayOutputStream file : List.of(income, expense, full)) {
            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.toByteArray()))) {
                List<XSSFShape> shapes = workbook.getSheetAt(0).getDrawingPatriarch().getShapes();
                assertEquals(1, shapes.size());
                XSSFPicture stamp = (XSSFPicture) shapes.get(0);
                assertEquals(0, stamp.getClientAnchor().getRow1());
                assertEquals(0, stamp.getClientAnchor().getRow2()); // does not cover the headings
                assertEquals("image/png", stamp.getPictureData().getMimeType());
                assertTrue(stamp.getPictureData().getData().length > 0);
            }
        }
    }

    @Test
    void transfersAreListedAndLeftOutOfTheTotals() throws Exception {
        LocalDateTime date = LocalDateTime.of(2026, 2, 5, 8, 30);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(output, List.of(
                TransactionDTO.builder().type(TransactionType.TRANSFER).name("ATM").amount(new BigDecimal("500")).date(date).build(),
                TransactionDTO.builder().type(TransactionType.EXPENSE).name("Tea").amount(new BigDecimal("10")).date(date).build()));

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            Sheet sheet = workbook.getSheet("All Transactions");
            assertEquals("Transfer", sheet.getRow(2).getCell(1).getStringCellValue());
            assertEquals("", sheet.getRow(2).getCell(3).getStringCellValue());
            assertEquals(0.0, sheet.getRow(5).getCell(4).getNumericCellValue()); // all income
            assertEquals(10.0, sheet.getRow(6).getCell(4).getNumericCellValue()); // all expense
        }
    }

    @Test
    void totalsAreRoundedAndTheirLabelsFit() throws Exception {
        LocalDateTime date = LocalDateTime.of(2026, 2, 5, 8, 30);
        List<TransactionDTO> incomes = List.of(TransactionDTO.builder().type(TransactionType.INCOME).name("a").amount(new BigDecimal("0.30")).date(date).build());
        List<TransactionDTO> expenses = java.util.stream.Stream.of("0.10", "0.20")
                .map(amount -> TransactionDTO.builder().type(TransactionType.EXPENSE).name("b").amount(new BigDecimal(amount)).date(date).build())
                .toList();

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(output, java.util.stream.Stream.concat(incomes.stream(), expenses.stream()).toList());

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            Sheet sheet = workbook.getSheet("All Transactions");
            // a zero balance must not be a tiny negative number, shown as -0.00
            assertEquals("0.0", String.valueOf(sheet.getRow(8).getCell(4).getNumericCellValue()));
            assertTrue(sheet.getColumnWidth(3) >= 14 * 256);
        }
    }
}
