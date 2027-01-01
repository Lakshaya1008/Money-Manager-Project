package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.TransactionType;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.util.Units;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
public class ExcelService {

    // Column widths are counted in characters. Sizing from the fonts would need them installed on the server.
    private static final int MIN_WIDTH = 8;
    private static final int MAX_WIDTH = 60;
    private static final int DATE_WIDTH = 14; // "03 Apr 2026", otherwise shown as ########
    private static final int AMOUNT_WIDTH = 18;
    private static final int TOTAL_LABEL_WIDTH = 20; // "Income less expense" in bold

    private static final int HEADER_ROW = 1; // the row above holds the stamp
    private static final int STAMP_SIZE = 48; // pixels, square
    private static final byte[] STAMP = stamp();
    // Excel counts days from 1900, so an older date can only be written as text, in the same style.
    private static final DateTimeFormatter OLD_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    // Grouped the Indian way (1,25,000). The conditions follow the value on screen, so filtered totals stay right.
    private static final String RUPEES = "[>=10000000]\"₹\"##\\,##\\,##\\,##0.00;"
            + "[>=100000]\"₹\"##\\,##\\,##0.00;\"₹\"##,##0.00";

    private record Entry(LocalDateTime date, String type, String name, String category, double amount) {
    }

    public void writeIncomesToExcel(OutputStream httpStream, List<TransactionDTO> incomes) throws IOException {
        write(httpStream, "Incomes", incomes.stream().map(ExcelService::entry).toList(), false);
    }

    public void writeExpensesToExcel(OutputStream httpStream, List<TransactionDTO> expenses) throws IOException {
        write(httpStream, "Expenses", expenses.stream().map(ExcelService::entry).toList(), false);
    }

    /** Money moved between accounts: it is neither earned nor spent, and the category says from where to where. */
    public void writeTransfersToExcel(OutputStream httpStream, List<TransactionDTO> transfers) throws IOException {
        write(httpStream, "Transfers", transfers.stream().map(ExcelService::entry).toList(), false);
    }

    /** Every kind on one sheet. Transfers are listed, and the totals add only income and expense. */
    public void writeFullReportToExcel(OutputStream httpStream, List<TransactionDTO> all) throws IOException {
        List<Entry> entries = new ArrayList<>(all.stream().map(ExcelService::entry).toList());
        // newest first, entries without a date last
        entries.sort(Comparator.comparing(Entry::date, Comparator.nullsLast(Comparator.reverseOrder())));
        write(httpStream, "All Transactions", entries, true);
    }

    private static Entry entry(TransactionDTO t) {
        String type = switch (t.type()) {
            case INCOME -> "Income";
            case EXPENSE -> "Expense";
            case TRANSFER -> "Transfer";
        };
        String category = t.categoryName() != null ? t.categoryName()
                : t.type() == TransactionType.TRANSFER ? "" : "N/A";
        return new Entry(t.date(), type, t.name() != null ? t.name() : "N/A", category,
                t.amount() != null ? t.amount().doubleValue() : 0);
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

            addStamp(workbook, sheet);
            Row header = sheet.createRow(HEADER_ROW);
            for (int i = 0; i < headers.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers.get(i));
                cell.setCellStyle(styles.header);
            }

            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                Row row = sheet.createRow(HEADER_ROW + 1 + i);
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
                } else if (entry.date().getYear() < 1900) {
                    date.setCellValue(entry.date().format(OLD_DATE));
                } else {
                    date.setCellValue(entry.date().toLocalDate());
                    date.setCellStyle(styles.date);
                }
            }

            sheet.createFreezePane(0, HEADER_ROW + 1);
            sheet.setAutoFilter(new CellRangeAddress(HEADER_ROW, HEADER_ROW + entries.size(), 0, headers.size() - 1));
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

    // The round rupee stamp of the app, floating over an empty first row.
    private static void addStamp(Workbook workbook, Sheet sheet) {
        sheet.createRow(0).setHeightInPoints((float) Units.pixelToPoints(STAMP_SIZE + 4));
        ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
        anchor.setAnchorType(ClientAnchor.AnchorType.DONT_MOVE_AND_RESIZE);
        // Given as a size in pixels, so the column widths cannot stretch it.
        anchor.setCol1(0);
        anchor.setRow1(0);
        anchor.setCol2(0);
        anchor.setRow2(0);
        anchor.setDx1(2 * Units.EMU_PER_PIXEL);
        anchor.setDy1(2 * Units.EMU_PER_PIXEL);
        anchor.setDx2((2 + STAMP_SIZE) * Units.EMU_PER_PIXEL);
        anchor.setDy2((2 + STAMP_SIZE) * Units.EMU_PER_PIXEL);
        sheet.createDrawingPatriarch().createPicture(anchor,
                workbook.addPicture(STAMP, Workbook.PICTURE_TYPE_PNG));
    }

    private static byte[] stamp() {
        try (InputStream png = ExcelService.class.getResourceAsStream("/stamp.png")) {
            return Objects.requireNonNull(png, "stamp.png is missing").readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // One empty row keeps the totals out of the filter, so sorting never moves them.
    private static void addTotals(Sheet sheet, Styles styles, List<Entry> entries, int column, boolean withType) {
        String letter = String.valueOf((char) ('A' + column));
        // Formulas count rows from 1.
        int first = HEADER_ROW + 2;
        int last = HEADER_ROW + 1 + entries.size();
        String amounts = letter + first + ":" + letter + last;
        int row = HEADER_ROW + 2 + entries.size();
        if (!withType) {
            // SUBTOTAL(109) adds only the rows the filter is showing.
            total(sheet, styles, row, column, "Total", "ROUND(SUBTOTAL(109," + amounts + "),2)", sum(entries, null));
            return;
        }
        double income = sum(entries, "Income");
        double expense = sum(entries, "Expense");
        String types = "B" + first + ":B" + last;
        total(sheet, styles, row, column, "All income", "ROUND(SUMIF(" + types + ",\"Income\"," + amounts + "),2)", income);
        total(sheet, styles, row + 1, column, "All expense", "ROUND(SUMIF(" + types + ",\"Expense\"," + amounts + "),2)", expense);
        total(sheet, styles, row + 2, column, "Income less expense", "ROUND(" + letter + (row + 1) + "-" + letter + (row + 2) + ",2)", round(income - expense));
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
