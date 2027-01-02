package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.service.ExcelService;
import in.lakshayajain.moneymanager.service.TransactionService;
import in.lakshayajain.moneymanager.util.DateRange;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

@RestController
@RequestMapping("/excel")
@RequiredArgsConstructor
public class ExcelController {

    private final ExcelService excelService;
    private final TransactionService transactionService;

    @GetMapping("/download/income")
    public void downloadIncomeExcel(HttpServletResponse response) throws IOException {
        List<TransactionDTO> incomes = transactionService.thisMonth(TransactionType.INCOME);
        attach(response, "income.xlsx");
        excelService.writeIncomesToExcel(response.getOutputStream(), incomes);
    }

    @GetMapping("/download/expense")
    public void downloadExpenseExcel(HttpServletResponse response) throws IOException {
        List<TransactionDTO> expenses = transactionService.thisMonth(TransactionType.EXPENSE);
        attach(response, "expense.xlsx");
        excelService.writeExpensesToExcel(response.getOutputStream(), expenses);
    }

    @GetMapping("/download/full")
    public void downloadFullReport(
            HttpServletResponse response,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(required = false, defaultValue = "") String keyword,
            @RequestParam(required = false, defaultValue = "0") long accountId
    ) throws IOException {
        List<TransactionDTO> entries = transactionService.search(EnumSet.allOf(TransactionType.class), accountId,
                DateRange.of(startDate, endDate), keyword);
        attach(response, "full_report_" + span(startDate, endDate) + ".xlsx");
        excelService.writeFullReportToExcel(response.getOutputStream(), entries);
    }

    @GetMapping("/download/filtered")
    public void downloadFilteredReport(
            HttpServletResponse response,
            @RequestParam String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(required = false, defaultValue = "") String keyword,
            @RequestParam(required = false, defaultValue = "date") String sortField,
            @RequestParam(required = false, defaultValue = "desc") String sortOrder,
            @RequestParam(required = false, defaultValue = "0") long accountId
    ) throws IOException {
        EnumSet<TransactionType> types = FilterController.types(type);
        List<TransactionDTO> entries = transactionService.search(types, accountId, DateRange.of(startDate, endDate),
                keyword, Pageable.unpaged(TransactionService.sort(sortField, sortOrder)));
        String kind = types.size() == 1 ? types.iterator().next().name().toLowerCase() : "all";
        attach(response, kind + "_filtered_" + span(startDate, endDate) + ".xlsx");
        switch (kind) {
            case "income" -> excelService.writeIncomesToExcel(response.getOutputStream(), entries);
            case "expense" -> excelService.writeExpensesToExcel(response.getOutputStream(), entries);
            case "transfer" -> excelService.writeTransfersToExcel(response.getOutputStream(), entries);
            default -> excelService.writeFullReportToExcel(response.getOutputStream(), entries);
        }
    }

    private static void attach(HttpServletResponse response, String name) {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=" + name);
    }

    private static String span(LocalDateTime start, LocalDateTime end) {
        return (start != null ? start.toLocalDate().toString() : "all") + "_to_"
                + (end != null ? end.toLocalDate().toString() : "latest");
    }
}
