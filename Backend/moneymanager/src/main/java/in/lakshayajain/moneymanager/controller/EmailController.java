package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.security.RateLimiter;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.service.*;
import in.lakshayajain.moneymanager.util.EmailLayout;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/email")
@RequiredArgsConstructor
public class EmailController {

    private final ExcelService excelService;
    private final IncomeService incomeService;
    private final ExpenseService expenseService;
    private final EmailService emailService;
    private final ProfileService profileService;
    private final RateLimiter rateLimiter;

    @PostMapping("/income-excel")
    public ResponseEntity<Map<String, Object>> emailIncomeExcel() throws IOException {
        ProfileEntity profile = senderWithinLimit();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        excelService.writeIncomesToExcel(baos, incomeService.getCurrentMonthIncomesForCurrentUser());
        emailService.sendEmailWithAttachment(EmailKind.REPORTS, profile.getEmail(),
                "Your Income Excel Report",
                attachmentNote(profile, "income"),
                baos.toByteArray(),
                "income.xlsx");
        return ResponseEntity.ok(buildSuccessResponse("Income report sent successfully to " + profile.getEmail()));
    }

    @PostMapping("/expense-excel")
    public ResponseEntity<Map<String, Object>> emailExpenseExcel() throws IOException {
        ProfileEntity profile = senderWithinLimit();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        excelService.writeExpensesToExcel(baos, expenseService.getCurrentMonthExpensesForCurrentUser());
        emailService.sendEmailWithAttachment(EmailKind.REPORTS,
                profile.getEmail(),
                "Your Expense Excel Report",
                attachmentNote(profile, "expenses"),
                baos.toByteArray(),
                "expenses.xlsx");
        return ResponseEntity.ok(buildSuccessResponse("Expense report sent successfully to " + profile.getEmail()));
    }

    // All accounts share one daily email allowance.
    private ProfileEntity senderWithinLimit() {
        ProfileEntity profile = profileService.getCurrentProfile();
        if (!rateLimiter.tryAcquire("report-mail:" + profile.getId(), 5)) {
            throw ProfileService.tooManyRequests();
        }
        if (!rateLimiter.tryAcquireDaily("report-day:" + profile.getId(), 10)) {
            throw ProfileService.dailyLimitReached();
        }
        return profile;
    }

    private String attachmentNote(ProfileEntity profile, String what) {
        return EmailLayout.page(profile.getFullName(), "Your " + what + " for this month",
                EmailLayout.paragraph("The Excel file is attached."),
                "You asked for this file from Money Manager.");
    }

    private Map<String, Object> buildSuccessResponse(String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("status", 200);
        response.put("message", message);
        return response;
    }
}
