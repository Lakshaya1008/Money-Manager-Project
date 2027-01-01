package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.util.EmailLayout;
import in.lakshayajain.moneymanager.config.TimeConfig;
import in.lakshayajain.moneymanager.dto.AccountDTO;
import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.AccountType;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.repository.ProfileRepository;
import in.lakshayajain.moneymanager.util.DateRange;
import in.lakshayajain.moneymanager.util.UnsubscribeTokens;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Emails are first written to email_jobs and then sent from there, so a failed send is retried and
 * a restart loses nothing. If the server was asleep at the scheduled time, the jobs are added when it wakes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private static final String REMINDER = "REMINDER";
    private static final String REPORT = "REPORT";
    private static final String BILL = "BILL";
    private static final int MAX_ATTEMPTS = 5;
    private static final int REPORT_HOUR = 6;
    private static final int BILL_HOUR = 9;
    private static final int BILL_NOTICE_DAYS = 3;
    private static final int REMINDER_HOUR = 22;

    private final JdbcTemplate jdbc;
    private final ProfileRepository profileRepository;
    private final EmailService emailService;
    private final TransactionService transactionService;
    private final AccountService accountService;
    private final ExcelService excelService;
    private final UnsubscribeTokens unsubscribeTokens;
    private final Clock clock;

    @Value("${money.manager.frontend.url}")
    private String frontendUrl;

    @Value("${app.scheduling.enabled:true}")
    private boolean schedulingEnabled;

    private record Job(long id, long profileId, String kind, LocalDate date, int attempts) {
    }

    @Scheduled(cron = "0 0 22 * * *", zone = TimeConfig.ZONE)
    @SchedulerLock(name = "queueReminders")
    public void queueReminders() {
        queue(REMINDER, LocalDate.now(clock));
    }

    /** The report for a day goes out the next morning, so late entries are included. */
    @Scheduled(cron = "0 0 6 * * *", zone = TimeConfig.ZONE)
    @SchedulerLock(name = "queueReports")
    public void queueReports() {
        queue(REPORT, LocalDate.now(clock).minusDays(1));
    }

    /** One email for the bills due on a day, up to three days ahead. The job's date is the due date. */
    @Scheduled(cron = "0 0 9 * * *", zone = TimeConfig.ZONE)
    @SchedulerLock(name = "queueBills")
    public void queueBills() {
        LocalDate today = LocalDate.now(clock);
        int added = jdbc.update("""
                INSERT INTO email_jobs (profile_id, kind, report_date, next_attempt_at)
                SELECT DISTINCT r.profile_id, ?, r.next_date, CAST(? AS TIMESTAMP)
                FROM recurring_transactions r JOIN profile p ON p.id = r.profile_id
                WHERE p.is_active AND p.emails_enabled AND r.type = 'EXPENSE' AND NOT r.is_paused
                  AND r.next_date BETWEEN ? AND ? AND (r.end_date IS NULL OR r.next_date <= r.end_date)
                ON CONFLICT (profile_id, kind, report_date) DO NOTHING""",
                BILL, LocalDateTime.now(clock), Date.valueOf(today), Date.valueOf(today.plusDays(BILL_NOTICE_DAYS)));
        log.info("Queued {} bill reminders", added);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void queueWhatWasMissed() {
        if (!schedulingEnabled) {
            return;
        }
        int hour = LocalDateTime.now(clock).getHour();
        if (hour >= REPORT_HOUR) {
            queue(REPORT, LocalDate.now(clock).minusDays(1));
        }
        if (hour >= BILL_HOUR) {
            queueBills();
        }
        if (hour >= REMINDER_HOUR) {
            queue(REMINDER, LocalDate.now(clock));
        }
    }

    private void queue(String kind, LocalDate date) {
        int added = jdbc.update("""
                INSERT INTO email_jobs (profile_id, kind, report_date, next_attempt_at)
                SELECT id, ?, ?, ? FROM profile WHERE is_active
                  AND CASE WHEN ? THEN emails_enabled ELSE reports_enabled END
                ON CONFLICT (profile_id, kind, report_date) DO NOTHING""",
                kind, Date.valueOf(date), LocalDateTime.now(clock), kind.equals(REMINDER));
        log.info("Queued {} {} emails for {}", added, kind, date);
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    @SchedulerLock(name = "sendQueuedEmails")
    public void sendQueuedEmails() {
        List<Job> jobs = jdbc.query("""
                        SELECT id, profile_id, kind, report_date, attempts FROM email_jobs
                        WHERE status = 'PENDING' AND next_attempt_at <= ? ORDER BY next_attempt_at, id LIMIT 100""",
                (row, i) -> new Job(row.getLong(1), row.getLong(2), row.getString(3),
                        row.getDate(4).toLocalDate(), row.getInt(5)),
                LocalDateTime.now(clock));
        if (jobs.isEmpty()) {
            return;
        }
        Map<Long, ProfileEntity> profiles = profileRepository
                .findAllById(jobs.stream().map(Job::profileId).distinct().toList())
                .stream().collect(Collectors.toMap(ProfileEntity::getId, Function.identity()));

        // Reports: read each day's entries for everyone at once, not once per user.
        Map<LocalDate, List<Long>> reportIds = jobs.stream().filter(j -> j.kind().equals(REPORT))
                .collect(Collectors.groupingBy(Job::date, Collectors.mapping(Job::profileId, Collectors.toList())));
        Map<LocalDate, Map<Long, List<TransactionDTO>>> loaded = new HashMap<>();
        reportIds.forEach((date, ids) -> {
            try {
                loaded.put(date, load(ids, date));
            } catch (Exception e) {
                // One user's unreadable entry must not stop everyone: load them one by one below.
                log.warn("Could not load the entries for {} together: {}", date, e.getMessage());
            }
        });

        for (Job job : jobs) {
            ProfileEntity profile = profiles.get(job.profileId());
            boolean stale = !job.kind().equals(REPORT) && job.date().isBefore(LocalDate.now(clock));
            if (profile == null || !wants(profile, job.kind()) || stale) {
                finish(job, "SKIPPED");
                continue;
            }
            if (!claim(job)) {
                continue;
            }
            try {
                if (job.kind().equals(REMINDER)) {
                    sendReminder(profile);
                } else if (job.kind().equals(BILL)) {
                    List<Row> bills = billsDue(profile, job.date());
                    if (bills.isEmpty()) { // changed or paused since it was queued
                        finish(job, "SKIPPED");
                        continue;
                    }
                    sendBills(profile, job.date(), bills);
                } else {
                    Map<Long, List<TransactionDTO>> byProfile = loaded.containsKey(job.date())
                            ? loaded.get(job.date())
                            : load(List.of(profile.getId()), job.date());
                    List<TransactionDTO> entries = byProfile.getOrDefault(profile.getId(), List.of());
                    // a day with only transfers had no money come in or go out
                    if (entries.stream().allMatch(t -> t.type() == TransactionType.TRANSFER)) {
                        finish(job, "SKIPPED");
                        continue;
                    }
                    sendReport(profile, job.date(), entries);
                }
                finish(job, "SENT");
            } catch (Exception e) {
                retryLater(job, e);
            }
        }
    }

    private static boolean wants(ProfileEntity profile, String kind) {
        return kind.equals(REPORT) ? profile.isReportsEnabled() : profile.isRemindersEnabled();
    }

    private Map<Long, List<TransactionDTO>> load(List<Long> profileIds, LocalDate date) {
        return transactionService.byProfiles(profileIds, DateRange.day(date));
    }

    private static List<TransactionDTO> ofType(List<TransactionDTO> entries, TransactionType type) {
        return entries.stream().filter(t -> t.type() == type).toList();
    }

    private static BigDecimal total(List<TransactionDTO> entries) {
        return entries.stream().map(TransactionDTO::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Takes the job just before sending, so a second copy of the app cannot send it too.
     * If this copy dies mid-send, the job becomes due again after 15 minutes.
     */
    private boolean claim(Job job) {
        LocalDateTime now = LocalDateTime.now(clock);
        return jdbc.update("""
                UPDATE email_jobs SET next_attempt_at = ?
                WHERE id = ? AND status = 'PENDING' AND next_attempt_at <= ?""",
                now.plusMinutes(15), job.id(), now) == 1;
    }

    private void finish(Job job, String status) {
        jdbc.update("UPDATE email_jobs SET status = ? WHERE id = ?", status, job.id());
    }

    private void retryLater(Job job, Exception e) {
        int attempts = job.attempts() + 1;
        log.warn("Email job {} failed (attempt {}): {}", job.id(), attempts, e.getMessage());
        jdbc.update("UPDATE email_jobs SET attempts = ?, status = ?, next_attempt_at = ? WHERE id = ?",
                attempts, attempts >= MAX_ATTEMPTS ? "FAILED" : "PENDING",
                LocalDateTime.now(clock).plusMinutes(15L * attempts), job.id());
    }

    private void sendReminder(ProfileEntity profile) {
        emailService.sendEmail(EmailKind.REMINDERS, profile.getEmail(), "Daily reminder: Log your income & expenses",
                EmailLayout.page(frontendUrl, profile.getFullName(), "Anything to write down today?",
                        EmailLayout.paragraph("Add today's income and expenses while you still remember them.")
                                + EmailLayout.paragraph("One line is enough, for example: 250 swiggy")
                                + EmailLayout.button("Open Money Manager", frontendUrl),
                        footer(profile)));
    }

    private List<Row> billsDue(ProfileEntity profile, LocalDate due) {
        return jdbc.query("""
                        SELECT r.name, c.name, r.amount, r.ask_amount FROM recurring_transactions r
                        JOIN tbl_categories c ON c.id = r.category_id
                        WHERE r.profile_id = ? AND r.type = 'EXPENSE' AND NOT r.is_paused AND r.next_date = ?
                          AND (r.end_date IS NULL OR r.next_date <= r.end_date) ORDER BY r.id""",
                (row, i) -> new Row(row.getString(1), row.getString(2) + (row.getBoolean(4) ? ", amount may differ" : ""),
                        row.getBigDecimal(3)),
                profile.getId(), Date.valueOf(due));
    }

    private void sendBills(ProfileEntity profile, LocalDate due, List<Row> bills) {
        String label = due.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH));
        StringBuilder content = new StringBuilder();
        table(content, "Due on " + label, bills);
        content.append(EmailLayout.button("Open Money Manager", frontendUrl + "/recurring"));
        emailService.sendEmail(EmailKind.REMINDERS, profile.getEmail(), "Bills due on " + label,
                EmailLayout.page(frontendUrl, profile.getFullName(), "Coming up", content.toString(), footer(profile)));
    }

    private void sendReport(ProfileEntity profile, LocalDate date, List<TransactionDTO> entries) throws IOException {
        String label = date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH));
        List<TransactionDTO> incomes = ofType(entries, TransactionType.INCOME);
        List<TransactionDTO> expenses = ofType(entries, TransactionType.EXPENSE);
        BigDecimal in = total(incomes);
        BigDecimal out = total(expenses);

        StringBuilder content = new StringBuilder(
                "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
                        + "style=\"background:#E3EDF6;margin:0 0 8px\">");
        summary(content, "Money in", in, EmailLayout.GREEN);
        summary(content, "Money out", out, EmailLayout.RED);
        summary(content, "Difference", in.subtract(out), EmailLayout.BLUE);
        content.append("</table>");

        DateRange monthToDate = new DateRange(date.withDayOfMonth(1).atStartOfDay(), DateRange.day(date).end());
        BigDecimal spentThisMonth = total(ofType(transactionService.byProfiles(List.of(profile.getId()), monthToDate)
                .getOrDefault(profile.getId(), List.of()), TransactionType.EXPENSE));
        // what is owned: a card's balance is money owed, not money you have
        BigDecimal balance = accountService.list(profile.getId()).stream()
                .filter(a -> a.type() != AccountType.CARD)
                .map(AccountDTO::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        content.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:0 0 8px\">");
        // Named, because the report for the last day of a month arrives in the next one.
        String month = date.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        summary(content, "Spent in " + month, spentThisMonth, EmailLayout.RED);
        summary(content, "Balance now", balance, EmailLayout.BLUE);
        content.append("</table>");
        table(content, "Income", incomes.stream()
                .map(i -> new Row(i.name(), i.categoryName(), i.amount())).toList());
        table(content, "Expenses", expenses.stream()
                .map(e -> new Row(e.name(), e.categoryName(), e.amount())).toList());
        content.append(EmailLayout.paragraph("The attached Excel file has every entry on one sheet."))
                .append(EmailLayout.button("Open Money Manager", frontendUrl));

        ByteArrayOutputStream file = new ByteArrayOutputStream();
        excelService.writeFullReportToExcel(file, entries);
        emailService.sendEmailWithAttachment(EmailKind.REMINDERS, profile.getEmail(), "Daily Report — " + label,
                EmailLayout.page(frontendUrl, profile.getFullName(), "Your day, " + label, content.toString(), footer(profile)),
                file.toByteArray(), "daily_report_" + date + ".xlsx");
    }

    private record Row(String name, String category, BigDecimal amount) {
    }

    private void summary(StringBuilder body, String title, BigDecimal amount, String colour) {
        // one total per row, so large amounts still fit on a phone
        body.append("<tr><td style=\"padding:8px 12px;font-size:13px;color:#3A4250\">").append(title)
                .append("</td><td style=\"padding:8px 12px;text-align:right\"><strong style=\"font-size:17px;color:").append(colour).append("\">")
                .append(EmailLayout.rupees(amount)).append("</strong></td></tr>");
    }

    private void table(StringBuilder body, String title, List<Row> rows) {
        body.append("<p style=\"margin:18px 0 6px;font-weight:600;color:").append(EmailLayout.BLUE).append("\">")
                .append(title).append("</p>");
        if (rows.isEmpty()) {
            body.append(EmailLayout.paragraph("Nothing recorded."));
            return;
        }
        String cell = "<td style=\"border-bottom:1px solid #C9D8E6;padding:8px 4px";
        body.append("<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"border-collapse:collapse;margin:0 0 14px\">");
        for (Row row : rows) {
            body.append("<tr>").append(cell).append(";word-break:break-word\">").append(HtmlUtils.htmlEscape(row.name()))
                    .append("<br><span style=\"font-size:12px;color:#5A6474\">")
                    .append(HtmlUtils.htmlEscape(row.category())).append("</span></td>")
                    .append(cell).append(";text-align:right;white-space:nowrap\">")
                    .append(EmailLayout.rupees(row.amount())).append("</td></tr>");
        }
        body.append("</table>");
    }

    private String footer(ProfileEntity profile) {
        return "You get these because reminder and report emails are on in your profile. <a href=\"" + frontendUrl + "/unsubscribe?token="
                + unsubscribeTokens.create(profile.getId()) + "\" style=\"color:#1D4E89\">Stop these emails</a>";
    }
}
