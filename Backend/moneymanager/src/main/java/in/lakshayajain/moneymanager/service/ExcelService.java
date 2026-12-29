package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.ExpenseDTO;
import in.lakshayajain.moneymanager.dto.IncomeDTO;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ExcelService {

    // Column widths are counted in characters. Sizing from the fonts would need them installed on the server.
    private static final int MIN_WIDTH = 8;
    private static final int MAX_WIDTH = 60;
    private static final int DATE_WIDTH = 14; // "03 Apr 2026", otherwise shown as ########
    private static final int AMOUNT_WIDTH = 18;
    private static final int TOTAL_LABEL_WIDTH = 16; // "Overall balance" in bold

    // Grouped the Indian way (1,25,000). The conditions follow the value on screen, so filtered totals stay right.
    private static final String RUPEES = "[>=10000000]\"₹\"##\\,##\\,##\\,##0.00;"
            + "[>=100000]\"₹\"##\\,##\\,##0.00;\"₹\"##,##0.00";

    private record Entry(LocalDateTime date, String type, String name, String category, double amount) {
    }

    public void writeIncomesToExcel(OutputStream httpStream, List<IncomeDTO> incomes) throws IOException {
        write(httpStream, "Incomes", incomes.stream().map(ExcelService::entry).toList(), false);
    }

    public void writeExpensesToExcel(OutputStream httpStream, List<ExpenseDTO> expenses) throws IOException {
        write(httpStream, "Expenses", expenses.stream().map(ExcelService::entry).toList(), false);
    }

    public void writeFullReportToExcel(OutputStream httpStream, List<IncomeDTO> incomes, List<ExpenseDTO> expenses) throws IOException {
        List<Entry> entries = new ArrayList<>(incomes.stream().map(ExcelService::entry).toList());
        entries.addAll(expenses.stream().map(ExcelService::entry).toList());
        // newest first, entries without a date last
        entries.sort(Comparator.comparing(Entry::date, Comparator.nullsLast(Comparator.reverseOrder())));
        write(httpStream, "All Transactions", entries, true);
    }

    private static Entry entry(IncomeDTO income) {
        return entry(income.getDate(), "Income", income.getName(), income.getCategoryName(), income.getAmount());
    }

    private static Entry entry(ExpenseDTO expense) {
        return entry(expense.getDate(), "Expense", expense.getName(), expense.getCategoryName(), expense.getAmount());
    }

    private static Entry entry(LocalDateTime date, String type, String name, String category, BigDecimal amount) {
        return new Entry(date, type, name != null ? name : "N/A", category != null ? category : "N/A",
                amount != null ? amount.doubleValue() : 0);
    }

    private static void write(OutputStream httpStream, String sheetName, List<Entry> entries, boolean withType)
            throws IOException {
        List<String> headers = new ArrayList<>(List.of("S.No", "Name", "Category", "Amount", "Date"));
        if (withType) {
            headers.add(1, "Type");
        }
        int amountColumn = headers.indexOf("Amount");

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetName);
            Styles styles = new Styles(workbook);
            int[] widths = headers.stream().mapToInt(h -> Math.max(h.length(), MIN_WIDTH)).toArray();
            widths[amountColumn] = AMOUNT_WIDTH;
            widths[headers.indexOf("Date")] = DATE_WIDTH;

            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers.get(i));
                cell.setCellStyle(styles.header);
            }

            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                Row row = sheet.createRow(i + 1);
                int column = 0;
                row.createCell(column++).setCellValue(i + 1);
                if (withType) {
                    row.createCell(column++).setCellValue(entry.type());
                }
                for (String text : List.of(entry.name(), entry.category())) {
                    widths[column] = Math.max(widths[column], Math.min(text.length(), MAX_WIDTH));
                    row.createCell(column++).setCellValue(text);
                }
                Cell amount = row.createCell(column++);
                amount.setCellValue(entry.amount());
                amount.setCellStyle(styles.rupees(entry.amount()));
                Cell date = row.createCell(column);
                if (entry.date() == null) {
                    date.setCellValue("N/A");
                } else {
                    date.setCellValue(entry.date().toLocalDate());
                    date.setCellStyle(styles.date);
                }
            }

            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new CellRangeAddress(0, entries.size(), 0, headers.size() - 1));
            if (!entries.isEmpty()) {
                widths[amountColumn - 1] = Math.max(widths[amountColumn - 1], TOTAL_LABEL_WIDTH);
                addTotals(sheet, styles, entries, amountColumn, withType);
            }
            for (int i = 0; i < widths.length; i++) {
                sheet.setColumnWidth(i, (widths[i] + 3) * 256);
            }
            workbook.getCreationHelper().createFormulaEvaluator().evaluateAll();
            workbook.write(baos);
        }
        httpStream.write(baos.toByteArray());
        httpStream.flush();
    }

    // One empty row keeps the totals out of the filter, so sorting never moves them.
    private static void addTotals(Sheet sheet, Styles styles, List<Entry> entries, int column, boolean withType) {
        String letter = String.valueOf((char) ('A' + column));
        String amounts = letter + "2:" + letter + (entries.size() + 1);
        int row = entries.size() + 2;
        if (!withType) {
            // SUBTOTAL(109) adds only the rows the filter is showing.
            total(sheet, styles, row, column, "Total", "ROUND(SUBTOTAL(109," + amounts + "),2)", sum(entries, null));
            return;
        }
        double income = sum(entries, "Income");
        double expense = sum(entries, "Expense");
        String types = "B2:B" + (entries.size() + 1);
        total(sheet, styles, row, column, "All income", "ROUND(SUMIF(" + types + ",\"Income\"," + amounts + "),2)", income);
        total(sheet, styles, row + 1, column, "All expense", "ROUND(SUMIF(" + types + ",\"Expense\"," + amounts + "),2)", expense);
        total(sheet, styles, row + 2, column, "Overall balance", "ROUND(" + letter + (row + 1) + "-" + letter + (row + 2) + ",2)", round(income - expense));
    }

    private static double sum(List<Entry> entries, String type) {
        return round(entries.stream().filter(e -> type == null || e.type().equals(type)).mapToDouble(Entry::amount).sum());
    }

    // Adding paise as binary fractions leaves tiny leftovers.
    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static void total(Sheet sheet, Styles styles, int rowIndex, int column, String label, String formula,
                              double value) {
        Row row = sheet.createRow(rowIndex);
        Cell name = row.createCell(column - 1);
        name.setCellValue(label);
        name.setCellStyle(styles.bold);
        Cell cell = row.createCell(column);
        cell.setCellFormula(formula);
        cell.setCellStyle(styles.boldRupees(value));
    }

    private static final class Styles {
        private final Workbook workbook;
        private final Font boldFont;
        private final CellStyle header;
        private final CellStyle bold;
        private final CellStyle date;
        private final Map<String, CellStyle> money = new HashMap<>();

        private Styles(Workbook workbook) {
            this.workbook = workbook;
            boldFont = workbook.createFont();
            boldFont.setBold(true);
            bold = workbook.createCellStyle();
            bold.setFont(boldFont);
            header = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(headerFont);
            // the bank blue of the app and emails, #1D4E89
            ((XSSFCellStyle) header).setFillForegroundColor(new XSSFColor(new byte[]{0x1D, 0x4E, (byte) 0x89}, null));
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            date = workbook.createCellStyle();
            date.setDataFormat(workbook.createDataFormat().getFormat("dd mmm yyyy"));
        }

        private CellStyle rupees(double value) {
            return money(format(value), false);
        }

        private CellStyle boldRupees(double value) {
            return money(format(value), true);
        }

        // A negative balance cannot use the conditions, and it never changes with filtering.
        private static String format(double value) {
            if (value >= 0) {
                return RUPEES;
            }
            if (value <= -10_000_000) {
                return "\"₹\"#\\,##\\,##\\,##0.00";
            }
            return value <= -100_000 ? "\"₹\"#\\,##\\,##0.00" : "\"₹\"#,##0.00";
        }

        private CellStyle money(String format, boolean isBold) {
            return money.computeIfAbsent(format + isBold, key -> {
                CellStyle style = workbook.createCellStyle();
                style.setDataFormat(workbook.createDataFormat().getFormat(format));
                if (isBold) {
                    style.setFont(boldFont);
                }
                return style;
            });
        }
    }
}
