package in.lakshayajain.moneymanager;

import in.lakshayajain.moneymanager.dto.AuthDTO;
import in.lakshayajain.moneymanager.exception.BaseException;
import in.lakshayajain.moneymanager.exception.EmailException;
import in.lakshayajain.moneymanager.service.EmailKind;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.repository.ProfileRepository;
import in.lakshayajain.moneymanager.security.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.dao.OptimisticLockingFailureException;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import in.lakshayajain.moneymanager.service.EmailService;
import in.lakshayajain.moneymanager.service.ProfileService;
import static org.junit.jupiter.api.Assertions.assertThrows;
import in.lakshayajain.moneymanager.service.NotificationService;
import org.mockito.ArgumentCaptor;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.Locale;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.util.ArrayList;
import java.util.List;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Calls the real application over HTTP, on a real PostgreSQL built by the Flyway migrations. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "jwt.secret=test-secret-that-is-long-enough-for-hs256-signing",
        "brevo.webhook.token=test-webhook-token",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.scheduling.enabled=false"})
class ApiTest {

    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    static {
        postgres.start();
    }

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    in.lakshayajain.moneymanager.service.RecurringService recurring;
    @Autowired
    java.time.Clock clock;
    @Autowired
    ProfileService profiles;
    @Autowired
    in.lakshayajain.moneymanager.service.AccountService accountService;
    @MockitoBean
    EmailService emailService;

    // the header picture, loaded from the website this server is set up with
    private static final String STAMP = "<img src=\"http://localhost:5173/email-stamp.png\"";
    @LocalServerPort
    int port;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    @Autowired
    RateLimiter rateLimiter;
    @Autowired
    ProfileRepository profileRepository;

    // Every test signs up from this one address, which would otherwise reach the limit.
    @BeforeEach
    void clearSignUpLimit() {
        rateLimiter.resetPrefix("register-ip:");
        rateLimiter.resetPrefix("mail-");
        rateLimiter.resetPrefix("login-ip:");
    }

    record Reply(int status, JsonNode body) {
    }

    Reply call(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1.0" + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        boolean isJson = response.headers().firstValue("content-type").orElse("").contains("json");
        return new Reply(response.statusCode(), isJson ? json.readTree(response.body()) : null);
    }

    static String newEmail() {
        return "u" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    Reply register(String email, String extra) throws Exception {
        return call("POST", "/register", null,
                "{\"fullName\":\"Test\",\"email\":\"" + email + "\",\"password\":\"secret123\"" + extra + "}");
    }

    Reply login(String email, String password) throws Exception {
        return call("POST", "/login", null, "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    Reply activate(String token, String password) throws Exception {
        return call("POST", "/activate", null, "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}");
    }

    long idOf(String email) {
        return jdbc.queryForObject("SELECT id FROM profile WHERE email = ?", Long.class, email);
    }

    /** Registers, activates and signs in, with both daily emails on; returns the token. */
    String user() throws Exception {
        String email = newEmail();
        String token = newAccount(email);
        // set in the database, so that nothing counts as a switch from off to on
        jdbc.update("UPDATE profile SET emails_enabled = TRUE, reports_enabled = TRUE, emails_asked = TRUE WHERE email = ?", email);
        return token;
    }

    /** As a new account is before it has answered which emails it wants. */
    String newAccount(String email) throws Exception {
        assertEquals(201, register(email, "").status());
        String activation = jdbc.queryForObject("SELECT activation_token FROM profile WHERE email = ?", String.class, email);
        assertEquals(200, activate(activation, "secret123").status());
        return login(email, "secret123").body().get("token").asString();
    }

    @Test
    void migrationsMatchTheEntitiesAndAddTheIndexes() {
        Integer indexes = jdbc.queryForObject("""
                SELECT count(*) FROM pg_indexes WHERE indexname IN ('idx_tx_profile_date', 'idx_tx_category',
                'uq_tx_request', 'idx_entries_account', 'uq_default_account', 'idx_categories_profile_type',
                'uq_category_name')""",
                Integer.class);
        assertEquals(7, indexes);
    }

    @Test
    void signingUpWithAnExistingIdCannotTouchThatAccount() throws Exception {
        String victim = newEmail();
        register(victim, "");
        long id = idOf(victim);

        Reply attacker = register(newEmail(), ",\"id\":" + id);

        assertEquals(201, attacker.status());
        assertEquals(victim, jdbc.queryForObject("SELECT email FROM profile WHERE id = ?", String.class, id));
    }

    @Test
    void loginDoesNotSayWhetherAnEmailExists() throws Exception {
        String email = newEmail();
        register(email, "");

        Reply unknown = login(newEmail(), "secret123");
        Reply wrongPassword = login(email, "wrong-password");

        assertEquals(401, unknown.status());
        assertEquals(401, wrongPassword.status());
        assertEquals(unknown.body().get("message"), wrongPassword.body().get("message"));
        assertEquals(401, login(email, "secret123").status(), "not yet activated looks like a wrong password");
    }

    @Test
    void repeatedWrongPasswordsAreBlocked() throws Exception {
        String email = newEmail();
        for (int attempt = 0; attempt < 5; attempt++) {
            assertEquals(401, login(email, "nope").status());
        }
        assertEquals(429, login(email, "nope").status());
    }

    @Test
    void blockedAttemptsFromOneAddressDoNotLockTheAccount() throws Exception {
        String email = newEmail();
        AuthDTO wrong = AuthDTO.builder().email(email).password("nope").build();
        for (int i = 0; i < 25; i++) {
            assertThrows(BaseException.class, () -> profiles.authenticateAndGenerateToken(wrong, "203.0.113.1"));
        }
        BaseException other = assertThrows(BaseException.class,
                () -> profiles.authenticateAndGenerateToken(wrong, "198.51.100.2"));
        assertEquals(401, other.getStatus().value());
    }

    @Test
    void changingThePasswordSignsOutOlderTokens() throws Exception {
        String oldToken = user();

        Reply changed = call("PUT", "/profile/change-password", oldToken,
                "{\"oldPassword\":\"secret123\",\"newPassword\":\"different123\"}");

        assertEquals(200, changed.status());
        assertEquals(401, call("GET", "/profile", oldToken, null).status());
        assertEquals(200, call("GET", "/profile", changed.body().get("token").asString(), null).status());
    }

    @Test
    void anExpiredActivationLinkIsRefused() throws Exception {
        String email = newEmail();
        register(email, "");
        jdbc.update("UPDATE profile SET activation_token_expiry = LOCALTIMESTAMP - INTERVAL '1 day' WHERE email = ?", email);
        String token = jdbc.queryForObject("SELECT activation_token FROM profile WHERE email = ?", String.class, email);

        assertEquals(404, activate(token, "secret123").status());
    }

    long category(String token, String type, String name) throws Exception {
        Reply reply = call("POST", "/categories", token, "{\"name\":\"" + name + "\",\"type\":\"" + type + "\"}");
        assertEquals(201, reply.status(), String.valueOf(reply.body()));
        return reply.body().get("id").asLong();
    }

    Reply expense(String token, long category, String amount, String date) throws Exception {
        return expense(token, category, amount, date, "");
    }

    Reply expense(String token, long category, String amount, String date, String extra) throws Exception {
        return call("POST", "/transactions", token, "{\"type\":\"expense\",\"name\":\"Lunch\",\"amount\":" + amount + ",\"categoryId\":" + category
                + (date == null ? "" : ",\"date\":\"" + date + "\"") + extra + "}");
    }

    @Test
    void aOneDayFilterIncludesTheWholeDayAndPages() throws Exception {
        String token = user();
        long category = category(token, "EXPENSE", "Snacks");
        expense(token, category, "10", "2026-12-10T13:00:00");
        expense(token, category, "20", "2026-12-10T23:30:00");
        String day = "{\"type\":\"expense\",\"startDate\":\"2026-12-10\",\"endDate\":\"2026-12-10\"";

        assertEquals(2, call("POST", "/filter", token, day + "}").body().size());
        assertEquals(1, call("POST", "/filter", token, day + ",\"size\":1,\"page\":1}").body().size());
    }

    @Test
    void aSearchWithNoDatesReachesOldAndFutureEntries() throws Exception {
        String token = user();
        long category = category(token, "EXPENSE", "Snacks");
        expense(token, category, "10", "1899-05-05T10:00:00");
        expense(token, category, "20", "2031-01-01T10:00:00");
        expense(token, category, "30", null);

        assertEquals(3, call("POST", "/filter", token, "{\"type\":\"expense\"}").body().size());
    }

    @Test
    void theFullReportIsEmailedToItsOwnerWithTheDatesAndSearchAskedFor() throws Exception {
        String token = user();
        String email = call("GET", "/profile", token, null).body().get("email").asString();
        long spending = category(token, "EXPENSE", "Snacks");
        long earning = category(token, "INCOME", "Job");
        expense(token, spending, "10", "2026-01-05T10:00:00");
        expense(token, spending, "20", "2031-01-01T10:00:00");
        assertEquals(201, call("POST", "/transactions", token,
                "{\"type\":\"income\",\"name\":\"Pay\",\"amount\":500,\"categoryId\":" + earning + ",\"date\":\"2026-01-10T10:00:00\"}").status());

        assertEquals(200, call("POST", "/email/full-excel", token, null).status());
        assertEquals(200, call("POST", "/email/full-excel?startDate=2026-01-01T00:00:00&endDate=2026-12-31T23:59:59&keyword=pay",
                token, null).status());

        ArgumentCaptor<byte[]> files = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<String> mail = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(2)).sendEmailWithAttachment(eq(EmailKind.REPORTS), eq(email), any(), mail.capture(),
                files.capture(), eq("full_report.xlsx"));
        assertTrue(mail.getValue().contains(STAMP));
        assertEquals(List.of("Lunch", "Pay", "Lunch"), namesIn(files.getAllValues().get(0)));
        assertEquals(List.of("Pay"), namesIn(files.getAllValues().get(1)));
    }

    // The entry names of a full report: below the stamp and header rows, up to the empty row before the totals.
    private static List<String> namesIn(byte[] xlsx) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet sheet = workbook.getSheet("All Transactions");
            List<String> names = new ArrayList<>();
            for (int row = 2; sheet.getRow(row) != null; row++) {
                names.add(sheet.getRow(row).getCell(2).getStringCellValue());
            }
            return names;
        }
    }

    @Test
    void anotherUserCannotTouchMyEntries() throws Exception {
        String mine = user();
        String theirs = user();
        long id = expense(mine, category(mine, "EXPENSE", "Snacks"), "10", null).body().get("id").asLong();

        assertEquals(404, call("PUT", "/transactions/" + id, theirs, "{\"name\":\"hacked\"}").status());
        assertEquals(404, call("DELETE", "/transactions/" + id, theirs, null).status());
        assertEquals(0, call("POST", "/filter", theirs, "{\"type\":\"expense\"}").body().size());
    }

    @Test
    void deletingACategoryInUseSaysWhy() throws Exception {
        String token = user();
        long category = category(token, "EXPENSE", "Snacks");
        expense(token, category, "10", null);

        Reply reply = call("DELETE", "/categories/" + category, token, null);

        assertEquals(400, reply.status());
        assertTrue(reply.body().get("message").asString().contains("linked income or expense"));
    }

    @Test
    void categoryNamesAreUniquePerTypeIgnoringCaseAndSpaces() throws Exception {
        String token = user();
        category(token, "EXPENSE", "Snacks");

        assertEquals(409, call("POST", "/categories", token, "{\"name\":\" snacks \",\"type\":\"EXPENSE\"}").status());
        category(token, "INCOME", "Snacks");
    }

    @Test
    void anActivatedUserStartsWithCategories() throws Exception {
        assertEquals(7, call("GET", "/categories", user(), null).body().size());
    }

    @Test
    void amountsThatWouldBeStoredAsZeroAreRefused() throws Exception {
        String token = user();
        long category = category(token, "EXPENSE", "Snacks");

        assertEquals(400, expense(token, category, "0.001", null).status());
        assertEquals(201, expense(token, category, "0.01", null).status());
    }

    @Test
    void healthChecksTheDatabase() throws Exception {
        assertEquals("UP", call("GET", "/health", null, null).body().get("status").asString());
    }

    @Autowired
    NotificationService notifications;

    @Test
    void theReportEscapesNamesIsSentOnceAndCanBeUnsubscribed() throws Exception {
        jdbc.update("UPDATE profile SET emails_enabled = FALSE, reports_enabled = FALSE");
        String token = user();
        long id = call("GET", "/profile", token, null).body().get("id").asLong();
        long category = category(token, "EXPENSE", "Snacks");
        String yesterday = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(1).toString();
        call("POST", "/transactions", token, "{\"type\":\"expense\",\"name\":\"<b>tea</b>\",\"amount\":5,\"categoryId\":" + category
                + ",\"date\":\"" + yesterday + "T23:30:00\"}");

        notifications.queueReports();
        notifications.queueReports();
        notifications.sendQueuedEmails();
        notifications.sendQueuedEmails();

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendEmailWithAttachment(eq(EmailKind.REMINDERS), any(), any(), body.capture(), any(), any());
        assertTrue(body.getValue().contains("&lt;b&gt;tea"));
        assertTrue(body.getValue().contains(STAMP));
        assertTrue(body.getValue().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ")
                .contains("Money in \u20B90 Money out \u20B95 Difference -\u20B95"));
        assertTrue(body.getValue().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ")
                // the month the report is about, which on the 1st is not the month it arrives in
                .contains("Spent in " + LocalDate.parse(yesterday).getMonth()
                        .getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " \u20B95 Balance now -\u20B95"));

        String link = body.getValue().substring(body.getValue().indexOf("unsubscribe?token=") + 18);
        String unsubscribe = link.substring(0, link.indexOf('"'));
        assertEquals(200, call("POST", "/unsubscribe", null, "{\"token\":\"" + unsubscribe + "\"}").status());
        assertEquals(400, call("POST", "/unsubscribe", null, "{\"token\":\"" + id + ".forged\"}").status());
        assertEquals(false, jdbc.queryForObject("SELECT emails_enabled OR reports_enabled FROM profile WHERE id = ?", Boolean.class, id));
    }

    @Test
    void mailToAnUnprovenAddressDoesNotRepeatTheTypedName() throws Exception {
        String email = newEmail();
        assertEquals(201, call("POST", "/register", null, "{\"fullName\":\"visit evil.example\",\"email\":\""
                + email + "\",\"password\":\"secret123\"}").status());
        call("POST", "/forgot-password", null, "{\"email\":\"" + email + "\"}");

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(3000).times(2)).sendEmail(eq(email), any(), body.capture());
        body.getAllValues().forEach(html -> assertFalse(html.contains("evil.example")));
    }

    @Test
    void aFailedEmailIsKeptForAnotherTry() throws Exception {
        jdbc.update("UPDATE profile SET emails_enabled = FALSE, reports_enabled = FALSE");
        String token = user();
        long id = call("GET", "/profile", token, null).body().get("id").asLong();
        doThrow(new RuntimeException("mail server down")).when(emailService)
                .sendEmail(eq(EmailKind.REMINDERS), any(), any(), any());

        notifications.queueReminders();
        notifications.sendQueuedEmails();

        assertEquals("PENDING 1", jdbc.queryForObject(
                "SELECT status || ' ' || attempts FROM email_jobs WHERE profile_id = ?", String.class, id));
    }

    @Test
    void apiDocsAreGenerated() throws Exception {
        assertTrue(call("GET", "/v3/api-docs", null, null).body().get("paths").has("/transactions"));
    }

    @Test
    void unreadableRequestsAreTheCallersFault() throws Exception {
        assertEquals(400, call("POST", "/register", null, "{not json").status());
        assertEquals(400, call("POST", "/register", null, "{}").status());
    }

    @Test
    void oneUsersBadDataDoesNotStopOtherUsersReports() throws Exception {
        String broken = user();
        String fine = user();
        for (String token : new String[]{broken, fine}) {
            long category = call("GET", "/categories/EXPENSE", token, null).body().get(0).get("id").asLong();
            assertEquals(201, call("POST", "/transactions", token,
                    "{\"type\":\"expense\",\"name\":\"Tea\",\"amount\":10,\"categoryId\":" + category + "}").status());
        }
        String brokenEmail = call("GET", "/profile", broken, null).body().get("email").asString();
        String fineEmail = call("GET", "/profile", fine, null).body().get("email").asString();
        jdbc.execute("ALTER TABLE tbl_categories DROP CONSTRAINT chk_category_type");
        jdbc.update("UPDATE tbl_categories SET type = 'broken' WHERE id IN "
                + "(SELECT e.category_id FROM transactions e JOIN profile p ON p.id = e.profile_id WHERE p.email = ?)",
                brokenEmail);
        jdbc.update("DELETE FROM email_jobs");
        jdbc.update("INSERT INTO email_jobs (profile_id, kind, report_date, next_attempt_at) "
                + "SELECT id, 'REPORT', ?, ? FROM profile WHERE email IN (?, ?)",
                LocalDate.now(ZoneId.of("Asia/Kolkata")), java.time.LocalDateTime.of(2000, 1, 1, 0, 0),
                brokenEmail, fineEmail);

        notifications.sendQueuedEmails();

        assertEquals("SENT", jdbc.queryForObject("SELECT status FROM email_jobs j JOIN profile p "
                + "ON p.id = j.profile_id WHERE p.email = ?", String.class, fineEmail));
        assertEquals(1, jdbc.queryForObject("SELECT attempts FROM email_jobs j JOIN profile p "
                + "ON p.id = j.profile_id WHERE p.email = ?", Integer.class, brokenEmail));
        jdbc.update("UPDATE tbl_categories SET type = 'EXPENSE' WHERE type = 'broken'");
    }

    @Test
    void excelFilesHaveTheirOwnAddress() throws Exception {
        String token = user();

        call("POST", "/email/income-excel", token, null);
        call("POST", "/email/expense-excel", token, null);

        verify(emailService, times(2)).sendEmailWithAttachment(eq(EmailKind.REPORTS), any(), any(), any(), any(), any());
    }

    /** What Brevo sends for one event, with the fields its documentation lists for an unsubscribe. */
    int brevoEvent(String webhookToken, String event, String email, String label) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1.0/brevo/events"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"event":"%s","email":"%s","id":1,"date":"2026-12-26 21:00:00","ts":1798300800,
                         "message-id":"<1@smtp-relay.mailin.fr>","ts_event":1798300800,"subject":"Daily reminder",
                         "X-Mailin-custom":%s,"tag":"","ts_epoch":1798300800000,"contact_id":0,"source":"API"}"""
                        .formatted(event, email, label == null ? null : '"' + label + '"')));
        if (webhookToken != null) {
            request.header("X-Webhook-Token", webhookToken);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void unsubscribingInGmailTurnsTheProfileSettingOff() throws Exception {
        String token = user();
        String email = call("GET", "/profile", token, null).body().get("email").asString();

        assertEquals(204, brevoEvent("test-webhook-token", "unsubscribed", email.toUpperCase(), "REMINDERS"));

        assertFalse(call("GET", "/profile", token, null).body().get("remindersEnabled").asBoolean());
        assertEquals(204, brevoEvent("test-webhook-token", "unsubscribed", newEmail(), "REMINDERS"),
                "an address without an account is nothing to complain about");
    }

    @Test
    void otherBrevoEventsLeaveRemindersOn() throws Exception {
        String token = user();
        String email = call("GET", "/profile", token, null).body().get("email").asString();

        assertEquals(204, brevoEvent("test-webhook-token", "unsubscribed", email, "REPORTS"));
        assertEquals(204, brevoEvent("test-webhook-token", "unsubscribed", email, "ACCOUNT"));
        assertEquals(204, brevoEvent("test-webhook-token", "unsubscribed", email, null));
        assertEquals(204, brevoEvent("test-webhook-token", "delivered", email, "REMINDERS"));

        assertTrue(call("GET", "/profile", token, null).body().get("remindersEnabled").asBoolean());
    }

    @Test
    void aStrangerCannotUnsubscribeSomeoneThroughTheWebhook() throws Exception {
        String token = user();
        String email = call("GET", "/profile", token, null).body().get("email").asString();

        assertEquals(401, brevoEvent(null, "unsubscribed", email, "REMINDERS"));
        assertEquals(401, brevoEvent("", "unsubscribed", email, "REMINDERS"));
        assertEquals(401, brevoEvent("wrong", "unsubscribed", email, "REMINDERS"));

        assertTrue(call("GET", "/profile", token, null).body().get("remindersEnabled").asBoolean());
    }

    @org.springframework.beans.factory.annotation.Autowired
    ProfileService profileService;

    @Test
    void unsubscribingCannotBeUndoneByAnOlderCopy() throws Exception {
        String email = newEmail();
        register(email, "");
        ProfileEntity older = profileRepository.findByEmail(email).orElseThrow();

        profileService.turnEmailsOff(email);

        assertThrows(OptimisticLockingFailureException.class, () -> profileRepository.save(older));
        assertFalse(profileRepository.findByEmail(email).orElseThrow().isRemindersEnabled());
    }

    @Test
    void anOlderCopyOfAnAccountCannotUndoANewerChange() throws Exception {
        String email = newEmail();
        register(email, "");
        ProfileEntity first = profileRepository.findByEmail(email).orElseThrow();
        ProfileEntity older = profileRepository.findByEmail(email).orElseThrow();

        first.setTokenVersion(1);
        profileRepository.save(first);
        older.setFullName("Changed from the older copy");

        assertThrows(OptimisticLockingFailureException.class, () -> profileRepository.save(older));
        assertEquals(1, profileRepository.findByEmail(email).orElseThrow().getTokenVersion());
    }

    @Test
    void hugeEmailsAndRequestsAreRefusedQuickly() throws Exception {
        assertTimeout(Duration.ofSeconds(5), () ->
                assertEquals(400, register(" ".repeat(60_000) + "!", "").status()));
        assertEquals(400, login("a".repeat(300) + "@example.com", "secret123").status());

        String huge = "{\"email\":\"" + "a".repeat(70_000) + "\"}";
        assertEquals(413, call("POST", "/forgot-password", null, huge).status());
        // sent in pieces, with no length given up front
        HttpRequest pieces = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1.0/forgot-password"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(huge.getBytes())))
                .build();
        assertEquals(400, client.send(pieces, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void signUpsAndReportEmailsAreLimited() throws Exception {
        String token = user();
        for (int i = 0; i < 5; i++) {
            assertEquals(200, call("POST", "/email/expense-excel", token, null).status());
        }
        assertEquals(429, call("POST", "/email/income-excel", token, null).status());

        // five more in a later window reach the day's ten, and the next is refused
        rateLimiter.resetPrefix("report-mail:");
        for (int i = 0; i < 5; i++) {
            assertEquals(200, call("POST", "/email/expense-excel", token, null).status());
        }
        rateLimiter.resetPrefix("report-mail:");
        assertEquals(429, call("POST", "/email/expense-excel", token, null).status());
        assertEquals(429, call("POST", "/email/full-excel", token, null).status());

        clearSignUpLimit();
        for (int i = 0; i < 20; i++) {
            assertEquals(201, register(newEmail(), "").status());
        }
        assertEquals(429, register(newEmail(), "").status());
    }

    @Test
    void resettingThePasswordActivatesAnAccountThatNeverWas() throws Exception {
        String email = newEmail();
        register(email, "");
        call("POST", "/forgot-password", null, "{\"email\":\"" + email + "\"}");
        ArgumentCaptor<String> mail = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(3000)).sendEmail(eq(email), eq("Reset your Money Manager password"), mail.capture());
        var link = Pattern.compile("reset-password\\?token=([0-9a-f-]+)").matcher(mail.getValue());
        assertTrue(link.find());
        assertTrue(mail.getValue().contains(STAMP));

        assertEquals(200, call("POST", "/reset-password", null,
                "{\"token\":\"" + link.group(1) + "\",\"newPassword\":\"newsecret123\"}").status());

        Reply signedIn = login(email, "newsecret123");
        assertEquals(200, signedIn.status());
        assertEquals(7, call("GET", "/categories", signedIn.body().get("token").asString(), null).body().size());
    }

    @Test
    void signingUpWithATakenEmailLooksTheSameAndTellsTheOwner() throws Exception {
        String email = newEmail();
        Reply first = register(email, "");
        String activation = jdbc.queryForObject("SELECT activation_token FROM profile WHERE email = ?", String.class, email);
        activate(activation, "secret123");

        Reply again = register(email, "");

        assertEquals(201, again.status());
        assertEquals(first.body().get("message"), again.body().get("message"));
        verify(emailService, timeout(3000)).sendEmail(eq(email), eq("You already have a Money Manager account"), any());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM profile WHERE email = ?", Integer.class, email));
    }

    @Test
    void activationNeedsThePasswordChosenAtSignUp() throws Exception {
        String email = newEmail();
        register(email, "");
        String activation = jdbc.queryForObject("SELECT activation_token FROM profile WHERE email = ?", String.class, email);

        assertEquals(400, activate(activation, "not-the-password").status());
        assertEquals(401, login(email, "secret123").status());
        assertEquals(200, activate(activation, "secret123").status());
    }

    @Test
    void changingThePasswordCancelsAResetLinkAndLimitsGuesses() throws Exception {
        String token = user();
        String email = call("GET", "/profile", token, null).body().get("email").asString();
        call("POST", "/forgot-password", null, "{\"email\":\"" + email + "\"}");

        Reply changed = call("PUT", "/profile/change-password", token,
                "{\"oldPassword\":\"secret123\",\"newPassword\":\"another123\"}");
        assertEquals(200, changed.status());
        assertEquals(null, jdbc.queryForObject("SELECT reset_password_token FROM profile WHERE email = ?", String.class, email));

        String newToken = changed.body().get("token").asString();
        String wrong = "{\"oldPassword\":\"nope-nope\",\"newPassword\":\"another123\"}";
        for (int i = 0; i < 5; i++) {
            assertEquals(400, call("PUT", "/profile/change-password", newToken, wrong).status());
        }
        assertEquals(429, call("PUT", "/profile/change-password", newToken, wrong).status());
    }

    @Test
    void aPasswordResetEndsALockoutAndLeavesDeletedCategoriesDeleted() throws Exception {
        String token = user();
        String email = call("GET", "/profile", token, null).body().get("email").asString();
        jdbc.update("DELETE FROM tbl_categories WHERE profile_id = ?", idOf(email));
        for (int i = 0; i < 6; i++) {
            login(email, "wrong-password");
        }
        assertEquals(429, login(email, "secret123").status());

        call("POST", "/forgot-password", null, "{\"email\":\"" + email + "\"}");
        ArgumentCaptor<String> mail = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(3000)).sendEmail(eq(email), eq("Reset your Money Manager password"), mail.capture());
        var link = Pattern.compile("reset-password\\?token=([0-9a-f-]+)").matcher(mail.getValue());
        assertTrue(link.find());
        call("POST", "/reset-password", null, "{\"token\":\"" + link.group(1) + "\",\"newPassword\":\"newsecret123\"}");

        Reply signedIn = login(email, "newsecret123");
        assertEquals(200, signedIn.status());
        assertEquals(0, call("GET", "/categories", signedIn.body().get("token").asString(), null).body().size());
    }

    @Test
    void storedDataPerUserIsCapped() throws Exception {
        String token = user();
        long id = call("GET", "/profile", token, null).body().get("id").asLong();
        jdbc.update("INSERT INTO tbl_categories (profile_id, name, type) SELECT ?, 'c' || n, 'EXPENSE' FROM generate_series(1, 193) n", id);

        assertEquals(400, call("POST", "/categories", token, "{\"name\":\"one too many\",\"type\":\"EXPENSE\"}").status());

        long category = call("GET", "/categories/EXPENSE", token, null).body().get(0).get("id").asLong();
        jdbc.update("INSERT INTO transactions (profile_id, category_id, type, name, date) "
                + "SELECT ?, ?, 'EXPENSE', 'e', LOCALTIMESTAMP FROM generate_series(1, 10000)", id, category);
        assertEquals(400, expense(token, category, "5", null).status());
    }

    @Test
    void bodiesOfOtherKindsAreNotReadFirst() throws Exception {
        String huge = "a=" + "a".repeat(70_000);
        HttpRequest form = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1.0/forgot-password"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .PUT(HttpRequest.BodyPublishers.ofString(huge))
                .build();
        assertEquals(413, client.send(form, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void signingUpAgainBeforeActivatingKeepsTheNewestDetails() throws Exception {
        String email = newEmail();
        register(email, "");
        call("POST", "/register", null,
                "{\"fullName\":\"New Name\",\"email\":\"" + email + "\",\"password\":\"newer-password\"}");
        String activation = jdbc.queryForObject("SELECT activation_token FROM profile WHERE email = ?", String.class, email);

        assertEquals(200, activate(activation, "newer-password").status());
        assertEquals("New Name", jdbc.queryForObject("SELECT full_name FROM profile WHERE email = ?", String.class, email));
    }

    @Test
    void theOtherFormsCannotUseUpThePasswordResetAllowance() throws Exception {
        String email = newEmail();
        register(email, "");
        String body = "{\"email\":\"" + email + "\"}";
        // more windows than one day's allowance of activation mail
        for (int i = 0; i < 3; i++) {
            rateLimiter.resetPrefix("activation:");
            for (int j = 0; j < 3; j++) {
                call("POST", "/resend-activation", null, body);
            }
        }
        verify(emailService, after(1000).times(5)).sendEmail(eq(email), eq("Activate your Money Manager account"), any());
        String lastSent = jdbc.queryForObject("SELECT activation_token FROM profile WHERE email = ?", String.class, email);
        rateLimiter.resetPrefix("activation:");
        call("POST", "/resend-activation", null, body);
        assertEquals(lastSent, jdbc.queryForObject("SELECT activation_token FROM profile WHERE email = ?", String.class, email),
                "past the limit, the link already in the inbox must keep working");

        for (int i = 0; i < 3; i++) {
            rateLimiter.resetPrefix("reset:");
            for (int j = 0; j < 3; j++) {
                assertEquals(200, call("POST", "/forgot-password", null, body).status());
            }
        }
        ArgumentCaptor<String> mails = ArgumentCaptor.forClass(String.class);
        verify(emailService, after(1000).times(3)).sendEmail(eq(email), eq("Reset your Money Manager password"), any());
        // captured in a second step: a waiting verify collects the same mails again on every look
        verify(emailService, times(3))
                .sendEmail(eq(email), eq("Reset your Money Manager password"), mails.capture());
        // the six requests past the limit left the last emailed link alone
        var link = Pattern.compile("reset-password\\?token=([0-9a-f-]+)");
        boolean someEmailedLinkWorks = false;
        for (String mail : mails.getAllValues()) {
            var found = link.matcher(mail);
            assertTrue(found.find());
            someEmailedLinkWorks |= call("POST", "/reset-password", null,
                    "{\"token\":\"" + found.group(1) + "\",\"newPassword\":\"newsecret123\"}").status() == 200;
        }
        assertTrue(someEmailedLinkWorks);
    }

    @Test
    void twoSignUpsAtOnceForOneEmailBothLookNormal() throws Exception {
        String email = newEmail();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> register(email, "").status());
            var second = pool.submit(() -> register(email, "").status());
            assertEquals(201, first.get());
            assertEquals(201, second.get());
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void aDailyAllowanceOutlivesARestartAndHoldsNoAddress() {
        String email = newEmail();
        assertTrue(rateLimiter.tryAcquireDaily("to:" + email, 1));
        // a new limiter has nothing in memory, like the app after a restart
        assertFalse(new RateLimiter(jdbc).tryAcquireDaily("to:" + email, 1));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM rate_limit WHERE limit_key LIKE ?",
                Integer.class, "%" + email + "%"));
        jdbc.update("UPDATE rate_limit SET window_start = window_start - 86400000");
        assertTrue(rateLimiter.tryAcquireDaily("to:" + email, 1), "a day later the allowance is back");
    }

    @Test
    void aResetThatActivatesAnAccountDropsTheNameTypedAtSignUp() throws Exception {
        String email = newEmail();
        register(email, "");
        String body = "{\"email\":\"" + email + "\"}";
        call("POST", "/forgot-password", null, body);
        ArgumentCaptor<String> mail = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(5000)).sendEmail(eq(email), eq("Reset your Money Manager password"), mail.capture());
        var link = Pattern.compile("reset-password\\?token=([0-9a-f-]+)").matcher(mail.getValue());
        assertTrue(link.find());

        call("POST", "/reset-password", null, "{\"token\":\"" + link.group(1) + "\",\"newPassword\":\"newsecret123\"}");

        assertEquals(email.substring(0, email.indexOf('@')),
                jdbc.queryForObject("SELECT full_name FROM profile WHERE email = ?", String.class, email));
    }

    private List<String> queuedFor(long profile) {
        return jdbc.queryForList("SELECT kind FROM email_jobs WHERE profile_id = ? ORDER BY kind", String.class, profile);
    }

    @Test
    void aNewAccountGetsNoDailyEmailsUntilItSaysWhich() throws Exception {
        String email = newEmail();
        String token = newAccount(email);
        long id = idOf(email);
        assertFalse(login(email, "secret123").body().get("emailsAsked").asBoolean());

        notifications.queueReminders();
        notifications.queueReports();
        assertEquals(List.of(), queuedFor(id));

        Reply answered = call("PUT", "/profile", token, "{\"remindersEnabled\":true,\"reportsEnabled\":false}");
        assertTrue(answered.body().get("emailsAsked").asBoolean());
        notifications.queueReminders();
        notifications.queueReports();
        assertEquals(List.of("REMINDER"), queuedFor(id));
    }

    @Test
    void sayingNoToBothIsStillAnAnswer() throws Exception {
        String token = newAccount(newEmail());

        Reply answered = call("PUT", "/profile", token, "{\"remindersEnabled\":false,\"reportsEnabled\":false}");

        assertTrue(answered.body().get("emailsAsked").asBoolean());
        assertTrue(call("GET", "/profile", token, null).body().get("emailsAsked").asBoolean());
        verify(emailService, times(0)).unblock(any());
    }

    /** The refresh cookie a reply set, as a browser would send it back. */
    private static String cookieOf(HttpResponse<String> response) {
        return response.headers().firstValue("set-cookie").orElseThrow().split(";")[0];
    }

    private HttpResponse<String> post(String path, String cookie, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1.0" + path))
                .header("Content-Type", "application/json")
                .POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> signIn(String email, String password) throws Exception {
        return post("/login", null, "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private String accessTokenOf(HttpResponse<String> response) {
        return json.readTree(response.body()).get("token").asString();
    }

    @Test
    void theRefreshCookieIsHiddenFromScriptsAndOtherSites() throws Exception {
        String email = newEmail();
        newAccount(email);

        String cookie = signIn(email, "secret123").headers().firstValue("set-cookie").orElseThrow();

        for (String part : List.of("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1.0", "Max-Age=2592000")) {
            assertTrue(cookie.contains(part), cookie);
        }
        String claims = new String(java.util.Base64.getUrlDecoder().decode(accessTokenOf(signIn(email, "secret123")).split("\\.")[1]));
        JsonNode times = json.readTree(claims);
        assertEquals(15 * 60, times.get("exp").asLong() - times.get("iat").asLong());
    }

    @Test
    void aUsedRefreshTokenStopsWorkingAfterAMinute() throws Exception {
        String email = newEmail();
        newAccount(email);
        String first = cookieOf(signIn(email, "secret123"));

        HttpResponse<String> renewed = post("/refresh", first, null);

        assertEquals(200, renewed.statusCode());
        assertEquals(200, call("GET", "/profile", accessTokenOf(renewed), null).status());
        // the answer above could have been lost on the way, so the same token is still taken for a short while
        assertEquals(200, post("/refresh", first, null).statusCode());
        jdbc.update("UPDATE refresh_tokens SET used_at = used_at - INTERVAL '2 minutes' WHERE profile_id = ?", idOf(email));
        assertEquals(401, post("/refresh", first, null).statusCode());
        assertEquals(200, post("/refresh", cookieOf(renewed), null).statusCode());
        assertEquals(401, post("/refresh", null, null).statusCode());
        assertEquals(401, post("/refresh", "refresh=made-up", null).statusCode());
    }

    @Test
    void signingOutEndsTheRefreshToken() throws Exception {
        String email = newEmail();
        newAccount(email);
        String cookie = cookieOf(signIn(email, "secret123"));

        HttpResponse<String> out = post("/logout", cookie, null);

        assertEquals(204, out.statusCode());
        assertTrue(out.headers().firstValue("set-cookie").orElseThrow().contains("Max-Age=0"));
        assertEquals(401, post("/refresh", cookie, null).statusCode());
    }

    @Test
    void signingInAgainEndsTheSignInThisBrowserHad() throws Exception {
        String email = newEmail();
        newAccount(email);
        String first = cookieOf(signIn(email, "secret123"));

        post("/login", first, "{\"email\":\"" + email + "\",\"password\":\"secret123\"}");

        assertEquals(401, post("/refresh", first, null).statusCode());
    }

    @Test
    void anExpiredRefreshTokenIsRefused() throws Exception {
        String email = newEmail();
        newAccount(email);
        String cookie = cookieOf(signIn(email, "secret123"));
        jdbc.update("UPDATE refresh_tokens SET expires_at = LOCALTIMESTAMP - INTERVAL '1 day' WHERE profile_id = ?", idOf(email));

        assertEquals(401, post("/refresh", cookie, null).statusCode());
    }

    @Test
    void changingThePasswordEndsOtherSignInsAndKeepsThisOne() throws Exception {
        String email = newEmail();
        String token = newAccount(email);
        String other = cookieOf(signIn(email, "secret123"));

        HttpRequest change = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1.0/profile/change-password"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .PUT(HttpRequest.BodyPublishers.ofString("{\"oldPassword\":\"secret123\",\"newPassword\":\"different123\"}"))
                .build();
        HttpResponse<String> changed = client.send(change, HttpResponse.BodyHandlers.ofString());

        assertEquals(401, post("/refresh", other, null).statusCode());
        assertEquals(200, post("/refresh", cookieOf(changed), null).statusCode());
    }

    @Test
    void resettingThePasswordEndsEverySignIn() throws Exception {
        String email = newEmail();
        newAccount(email);
        String cookie = cookieOf(signIn(email, "secret123"));
        call("POST", "/forgot-password", null, "{\"email\":\"" + email + "\"}");
        ArgumentCaptor<String> mail = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(5000)).sendEmail(eq(email), eq("Reset your Money Manager password"), mail.capture());
        var link = Pattern.compile("reset-password\\?token=([0-9a-f-]+)").matcher(mail.getValue());
        assertTrue(link.find());

        assertEquals(200, call("POST", "/reset-password", null,
                "{\"token\":\"" + link.group(1) + "\",\"newPassword\":\"newsecret123\"}").status());

        assertEquals(401, post("/refresh", cookie, null).statusCode());
    }

    long account(String token, String name, String opening) {
        long profile = profileOf(token);
        return jdbc.queryForObject("INSERT INTO accounts (profile_id, name, type, opening_balance) "
                + "VALUES (?, ?, 'BANK', CAST(? AS NUMERIC)) RETURNING id", Long.class, profile, name, opening);
    }

    private long profileOf(String token) {
        try {
            return call("GET", "/profile", token, null).body().get("id").asLong();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    long cash(String token) throws Exception {
        return call("GET", "/accounts", token, null).body().get(0).get("id").asLong();
    }

    String balance(String token, long account) throws Exception {
        for (JsonNode a : call("GET", "/accounts", token, null).body()) {
            if (a.get("id").asLong() == account) {
                return a.get("balance").decimalValue().setScale(2).toPlainString();
            }
        }
        throw new AssertionError("no account " + account);
    }

    Reply transfer(String token, long from, long to, String amount, String extra) throws Exception {
        return call("POST", "/transactions", token, "{\"type\":\"transfer\",\"name\":\"Move\",\"amount\":" + amount
                + ",\"accountId\":" + from + ",\"toAccountId\":" + to + extra + "}");
    }

    int entriesOf(String token) {
        return jdbc.queryForObject("SELECT count(*) FROM transactions WHERE profile_id = ?", Integer.class, profileOf(token));
    }

    @Test
    void aNewAccountHasCashAndBalancesAreAddedUpExactly() throws Exception {
        String token = user();
        long cash = cash(token);
        long spending = category(token, "EXPENSE", "Snacks");
        long earning = category(token, "INCOME", "Job");

        assertEquals(201, call("POST", "/transactions", token, "{\"type\":\"income\",\"name\":\"Pay\",\"amount\":0.30,"
                + "\"categoryId\":" + earning + "}").status());
        expense(token, spending, "0.10", null);
        expense(token, spending, "0.20", null);

        assertEquals("0.00", balance(token, cash));
    }

    @Test
    void theSameSaveSentTwiceMakesOneEntry() throws Exception {
        String token = user();
        long category = category(token, "EXPENSE", "Snacks");
        String body = "{\"type\":\"expense\",\"name\":\"Tea\",\"amount\":10,\"categoryId\":" + category
                + ",\"requestKey\":\"" + UUID.randomUUID() + "\"}";

        Reply first = call("POST", "/transactions", token, body);
        Reply again = call("POST", "/transactions", token, body);

        assertEquals(first.body().get("id"), again.body().get("id"));
        assertEquals(1, entriesOf(token));
    }

    @Test
    void theSameSaveSentTwiceAtOnceMakesOneEntry() throws Exception {
        String token = user();
        long category = category(token, "EXPENSE", "Snacks");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            for (int round = 0; round < 5; round++) {
                String body = "{\"type\":\"expense\",\"name\":\"Tea\",\"amount\":10,\"categoryId\":" + category
                        + ",\"requestKey\":\"" + UUID.randomUUID() + "\"}";
                var sends = pool.invokeAll(java.util.Collections.nCopies(8,
                        (java.util.concurrent.Callable<Reply>) () -> call("POST", "/transactions", token, body)));
                for (var send : sends) {
                    assertEquals(201, send.get().status(), String.valueOf(send.get().body()));
                    assertEquals(sends.get(0).get().body().get("id"), send.get().body().get("id"));
                }
            }
        } finally {
            pool.shutdown();
        }
        assertEquals(5, entriesOf(token));
    }

    @Test
    void aTransferMovesMoneyAndIsNotSpending() throws Exception {
        String token = user();
        long cash = cash(token);
        long bank = account(token, "Bank", "100");

        Reply moved = transfer(token, bank, cash, "40.50", "");

        assertEquals(201, moved.status(), String.valueOf(moved.body()));
        assertEquals("59.50", balance(token, bank));
        assertEquals("40.50", balance(token, cash));
        assertEquals("0.00", jdbc.queryForObject("SELECT sum(amount)::numeric(10,2)::text FROM account_entries "
                + "WHERE transaction_id = ?", String.class, moved.body().get("id").asLong()));
        assertEquals(0, call("POST", "/filter", token, "{\"type\":\"expense\"}").body().size());
        assertEquals(1, call("POST", "/filter", token, "{\"type\":\"transfer\"}").body().size());
        assertEquals(1, call("POST", "/filter", token, "{\"accountId\":" + cash + "}").body().size());
    }

    @Test
    void aRefusedTransferChangesNothing() throws Exception {
        String mine = user();
        String theirs = user();
        long cash = cash(mine);
        long bank = account(mine, "Bank", "100");

        assertEquals(404, transfer(mine, bank, cash(theirs), "10", "").status());
        assertEquals(404, transfer(mine, cash(theirs), bank, "10", "").status());
        assertEquals(400, transfer(mine, bank, bank, "10", "").status());
        assertEquals(400, transfer(mine, bank, cash, "0", "").status());
        assertEquals(400, call("POST", "/transactions", mine, "{\"type\":\"transfer\",\"name\":\"Move\",\"amount\":10,"
                + "\"accountId\":" + bank + "}").status());

        assertEquals("100.00", balance(mine, bank));
        assertEquals(0, entriesOf(mine));
    }

    @Test
    void transfersBothWaysAtOnceAllLand() throws Exception {
        String token = user();
        long cash = cash(token);
        long bank = account(token, "Bank", "1000");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            List<java.util.concurrent.Callable<Reply>> moves = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                boolean out = i % 2 == 0;
                moves.add(() -> transfer(token, out ? bank : cash, out ? cash : bank, out ? "10" : "3", ""));
            }
            for (var move : pool.invokeAll(moves)) {
                assertEquals(201, move.get().status(), String.valueOf(move.get().body()));
            }
        } finally {
            pool.shutdown();
        }
        assertEquals("930.00", balance(token, bank));
        assertEquals("70.00", balance(token, cash));
    }

    @Test
    void editingATransferChangesBothSidesAndKeepsWhatItWas() throws Exception {
        String token = user();
        long cash = cash(token);
        long bank = account(token, "Bank", "100");
        long id = transfer(token, bank, cash, "40", "").body().get("id").asLong();

        assertEquals(200, call("PUT", "/transactions/" + id, token, "{\"amount\":25}").status());
        assertEquals("75.00", balance(token, bank));
        assertEquals("25.00", balance(token, cash));
        assertEquals(400, call("PUT", "/transactions/" + id, token, "{\"type\":\"expense\"}").status());

        assertEquals(204, call("DELETE", "/transactions/" + id, token, null).status());
        assertEquals("100.00", balance(token, bank));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM transaction_history WHERE transaction_id = ?",
                Integer.class, id));
        assertEquals("[-40.00, 40.00]", jdbc.queryForObject("SELECT (SELECT jsonb_agg((e->'amount') ORDER BY (e->>'amount')::numeric) "
                + "FROM jsonb_array_elements(was->'entries') e)::text FROM transaction_history WHERE transaction_id = ? "
                + "ORDER BY id LIMIT 1", String.class, id));
    }

    @Test
    void changesToOneEntryAtOnceAllLand() throws Exception {
        String token = user();
        long bank = account(token, "Bank", "100");
        long id = transfer(token, bank, cash(token), "40", "").body().get("id").asLong();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            for (var change : pool.invokeAll(java.util.Collections.nCopies(16,
                    (java.util.concurrent.Callable<Reply>) () -> call("PUT", "/transactions/" + id, token, "{\"amount\":25}")))) {
                assertEquals(200, change.get().status(), String.valueOf(change.get().body()));
            }
        } finally {
            pool.shutdown();
        }
        assertEquals("75.00", balance(token, bank));
    }

    @Test
    void anAccountLeftWithoutCashGetsItWithItsFirstEntry() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Snacks");
        jdbc.update("DELETE FROM accounts WHERE profile_id = ?", profileOf(token));

        expense(token, spending, "5", null);

        assertEquals("-5.00", balance(token, cash(token)));
    }

    long openAccount(String token, String body) throws Exception {
        Reply made = call("POST", "/accounts", token, body);
        assertEquals(201, made.status(), String.valueOf(made.body()));
        return made.body().get("id").asLong();
    }

    JsonNode accountOf(String token, long id) throws Exception {
        for (JsonNode a : call("GET", "/accounts", token, null).body()) {
            if (a.get("id").asLong() == id) {
                return a;
            }
        }
        return null;
    }

    @Test
    void aDebitCardPurchaseLowersItsBankOnce() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Snacks");
        long bank = openAccount(token, "{\"name\":\"HDFC\",\"type\":\"BANK\",\"last4\":\"1234\",\"balance\":1000}");
        long card = call("POST", "/accounts/" + bank + "/payment-methods", token,
                "{\"type\":\"DEBIT_CARD\",\"label\":\"Debit card\",\"last4\":\"8890\"}").body().get("id").asLong();

        Reply bought = expense(token, spending, "200", null, ",\"accountId\":" + bank + ",\"paymentMethodId\":" + card);

        assertEquals(card, bought.body().get("paymentMethodId").asLong());
        assertEquals("800.00", balance(token, bank));
        assertEquals("0.00", balance(token, cash(token)));
        // the card belongs to that bank only
        assertEquals(400, expense(token, spending, "5", null, ",\"paymentMethodId\":" + card).status());
        // and comes off when the entry moves to another account
        Reply moved = call("PUT", "/transactions/" + bought.body().get("id").asLong(), token,
                "{\"accountId\":" + cash(token) + "}");
        assertTrue(moved.body().get("paymentMethodId").isNull());
    }

    @Test
    void onlyTheLastFourDigitsOfACardAreTaken() throws Exception {
        String token = user();
        long bank = openAccount(token, "{\"name\":\"HDFC\",\"type\":\"BANK\"}");

        assertEquals(400, call("POST", "/accounts", token,
                "{\"name\":\"SBI\",\"type\":\"CARD\",\"last4\":\"12345\"}").status());
        assertEquals(400, call("POST", "/accounts/" + bank + "/payment-methods", token,
                "{\"type\":\"DEBIT_CARD\",\"label\":\"Card\",\"last4\":\"4111111111111111\"}").status());
        assertEquals(400, call("POST", "/accounts/" + cash(token) + "/payment-methods", token,
                "{\"type\":\"UPI\",\"label\":\"me@upi\"}").status());
        // nor in a name
        assertEquals(400, call("POST", "/accounts", token, "{\"name\":\"4111 1111 1111 1111\",\"type\":\"CARD\"}").status());
        assertEquals(400, call("POST", "/accounts/" + bank + "/payment-methods", token,
                "{\"type\":\"DEBIT_CARD\",\"label\":\"4111-1111-1111-1111\"}").status());
    }

    @Test
    void typingTodaysBalanceMovesTheStartingFigureNotTheEntries() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Snacks");
        expense(token, spending, "300", null);
        long cash = cash(token);

        assertEquals(204, call("PUT", "/accounts/" + cash, token, "{\"balance\":500}").status());

        assertEquals("500.00", balance(token, cash));
        assertEquals("800.00", accountOf(token, cash).get("openingBalance").decimalValue().setScale(2).toPlainString());
    }

    @Test
    void payingACardBillIsNotSpending() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Snacks");
        long card = openAccount(token, "{\"name\":\"SBI card\",\"type\":\"CARD\",\"creditLimit\":50000}");
        long bank = openAccount(token, "{\"name\":\"HDFC\",\"type\":\"BANK\",\"balance\":5000}");
        expense(token, spending, "1200", null, ",\"accountId\":" + card);

        assertEquals(201, transfer(token, bank, card, "1200", "").status());

        assertEquals("0.00", balance(token, card));
        assertEquals("3800.00", balance(token, bank));
        assertEquals(1, call("POST", "/filter", token, "{\"type\":\"expense\"}").body().size());
        // and the transfer says where it went, for the downloads
        assertEquals("HDFC to SBI card",
                call("POST", "/filter", token, "{\"type\":\"transfer\"}").body().get(0).get("categoryName").asString());
    }

    @Test
    void closingAnAccountKeepsItsEntriesWhichCanStillBeEdited() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Snacks");
        long used = openAccount(token, "{\"name\":\"Old\",\"type\":\"WALLET\",\"balance\":5}");
        long unused = openAccount(token, "{\"name\":\"Spare\",\"type\":\"WALLET\"}");
        long entry = expense(token, spending, "5", null, ",\"accountId\":" + used).body().get("id").asLong();

        assertEquals(400, call("DELETE", "/accounts/" + cash(token), token, null).status()); // the default
        assertEquals(204, call("DELETE", "/accounts/" + used, token, null).status());
        assertEquals(204, call("DELETE", "/accounts/" + unused, token, null).status());

        assertTrue(accountOf(token, used).get("archived").asBoolean());
        assertNull(accountOf(token, unused));
        assertEquals(404, expense(token, spending, "5", null, ",\"accountId\":" + used).status());
        assertEquals(200, call("PUT", "/transactions/" + entry, token,
                "{\"name\":\"Renamed\",\"accountId\":" + used + "}").status());
    }

    @Test
    void oneAccountIsTheDefaultAndNewEntriesGoThere() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Snacks");
        long bank = openAccount(token, "{\"name\":\"HDFC\",\"type\":\"BANK\"}");

        assertEquals(204, call("POST", "/accounts/" + bank + "/default", token, null).status());

        assertTrue(accountOf(token, bank).get("isDefault").asBoolean());
        assertFalse(accountOf(token, cash(token)).get("isDefault").asBoolean());
        assertEquals(bank, expense(token, spending, "5", null).body().get("accountId").asLong());
    }

    @Test
    void anotherUsersAccountsAndCardsAreOutOfReach() throws Exception {
        String mine = user();
        String theirs = user();
        long bank = openAccount(theirs, "{\"name\":\"HDFC\",\"type\":\"BANK\"}");
        long card = call("POST", "/accounts/" + bank + "/payment-methods", theirs,
                "{\"type\":\"UPI\",\"label\":\"me@upi\"}").body().get("id").asLong();

        assertEquals(404, call("PUT", "/accounts/" + bank, mine, "{\"name\":\"Mine now\"}").status());
        assertEquals(404, call("DELETE", "/accounts/" + bank, mine, null).status());
        assertEquals(404, call("POST", "/accounts/" + bank + "/default", mine, null).status());
        assertEquals(404, call("POST", "/accounts/" + bank + "/payment-methods", mine,
                "{\"type\":\"UPI\",\"label\":\"x\"}").status());
        assertEquals(404, call("DELETE", "/payment-methods/" + card, mine, null).status());
        long spending = category(mine, "EXPENSE", "Snacks");
        assertEquals(400, expense(mine, spending, "5", null, ",\"paymentMethodId\":" + card).status());
    }

    @Test
    void addingTheSameAccountOrCardTwiceMakesOne() throws Exception {
        String token = user();
        String account = "{\"name\":\"ICICI\",\"type\":\"BANK\",\"balance\":10000,\"requestKey\":\"" + UUID.randomUUID() + "\"}";
        long bank = openAccount(token, account);
        assertEquals(bank, openAccount(token, account));
        String upi = "{\"type\":\"UPI\",\"label\":\"GPay\",\"requestKey\":\"" + UUID.randomUUID() + "\"}";
        call("POST", "/accounts/" + bank + "/payment-methods", token, upi);
        call("POST", "/accounts/" + bank + "/payment-methods", token, upi);

        assertEquals(2, call("GET", "/accounts", token, null).body().size()); // Cash and ICICI
        assertEquals(1, accountOf(token, bank).get("paymentMethods").size());
    }

    @Test
    void theSameAccountSentTwiceAtOnceAnswersBothTimes() throws Exception {
        String token = user();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            for (int round = 0; round < 3; round++) {
                String body = "{\"name\":\"Bank " + round + "\",\"type\":\"BANK\",\"requestKey\":\"" + UUID.randomUUID() + "\"}";
                for (var send : pool.invokeAll(java.util.Collections.nCopies(8,
                        (java.util.concurrent.Callable<Reply>) () -> call("POST", "/accounts", token, body)))) {
                    assertEquals(201, send.get().status(), String.valueOf(send.get().body()));
                }
            }
        } finally {
            pool.shutdown();
        }
        assertEquals(4, call("GET", "/accounts", token, null).body().size()); // Cash and three banks
    }

    @Test
    void anAccountWithMoneyInItCannotBeClosed() throws Exception {
        String token = user();
        long bank = openAccount(token, "{\"name\":\"Spare\",\"type\":\"BANK\",\"balance\":7000}");

        assertEquals(400, call("DELETE", "/accounts/" + bank, token, null).status());
        assertEquals(204, call("PUT", "/accounts/" + bank, token, "{\"balance\":0}").status());
        assertEquals(204, call("DELETE", "/accounts/" + bank, token, null).status());
    }

    long instruct(String token, long category, String extra) throws Exception {
        Reply made = call("POST", "/recurring", token, "{\"name\":\"Rent\",\"type\":\"expense\",\"amount\":900,"
                + "\"categoryId\":" + category + ",\"accountId\":" + cash(token) + ",\"dayOfMonth\":1" + extra + "}");
        assertEquals(201, made.status(), String.valueOf(made.body()));
        return made.body().get("id").asLong();
    }

    // as if the instruction had been made some months ago and the server asleep since
    private LocalDate dueSince(long instruction, int monthsAgo) {
        LocalDate date = LocalDate.now(clock).withDayOfMonth(1).minusMonths(monthsAgo);
        jdbc.update("UPDATE recurring_transactions SET next_date = ? WHERE id = ?", java.sql.Date.valueOf(date), instruction);
        return date;
    }

    @Test
    void missedMonthsAreAddedOnceHoweverOftenTheJobRuns() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Home");
        long rent = instruct(token, spending, "");
        assertEquals(0, entriesOf(token)); // saving an instruction adds nothing on the spot
        dueSince(rent, 2);

        recurring.addDue();
        recurring.addDue();

        assertEquals(3, entriesOf(token));
        assertEquals("-2700.00", balance(token, cash(token)));
        assertEquals(rent, call("POST", "/filter", token, "{}").body().get(0).get("recurringId").asLong());
        JsonNode after = call("GET", "/recurring", token, null).body().get(0);
        assertTrue(LocalDate.parse(after.get("nextDate").asString()).isAfter(LocalDate.now(clock)));
    }

    @Test
    void oneFailingInstructionDoesNotStopTheOthers() throws Exception {
        String full = user();
        String fine = user();
        long first = instruct(full, category(full, "EXPENSE", "Home"), "");
        long second = instruct(fine, category(fine, "EXPENSE", "Home"), "");
        // an entry that is already there for that date: the database refuses another
        LocalDate due = dueSince(first, 0);
        recurring.addDue();
        jdbc.update("UPDATE recurring_transactions SET next_date = ? WHERE id = ?", java.sql.Date.valueOf(due), first);
        dueSince(second, 0);

        recurring.addDue();

        assertEquals(1, entriesOf(full));
        assertEquals(1, entriesOf(fine));
        assertFalse(call("GET", "/recurring", full, null).body().get(0).get("lastError").isNull());
    }

    @Test
    void aBillWithAChangingAmountWaitsAndIsRecordedOnce() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Home");
        long bill = instruct(token, spending, ",\"askAmount\":true");
        LocalDate due = dueSince(bill, 1);

        recurring.addDue();
        assertEquals(0, entriesOf(token));
        String pay = "{\"dueDate\":\"" + due + "\",\"amount\":1234.50}";
        assertEquals(204, call("POST", "/recurring/" + bill + "/confirm", token, pay).status());
        assertEquals(400, call("POST", "/recurring/" + bill + "/confirm", token, pay).status());
        assertEquals(204, call("POST", "/recurring/" + bill + "/skip", token,
                "{\"dueDate\":\"" + due.plusMonths(1) + "\"}").status());

        assertEquals(1, entriesOf(token));
        assertEquals("-1234.50", balance(token, cash(token)));
    }

    @Test
    void pausedMonthsAreNotAddedLater() throws Exception {
        String token = user();
        long rent = instruct(token, category(token, "EXPENSE", "Home"), "");
        assertEquals(204, call("POST", "/recurring/" + rent + "/pause", token, null).status());
        dueSince(rent, 3);

        recurring.addDue();
        assertEquals(204, call("POST", "/recurring/" + rent + "/resume", token, null).status());
        recurring.addDue();

        assertTrue(entriesOf(token) <= 1); // one only when today is the 1st itself
    }

    @Test
    void anInstructionKeepsItsCategoryAndAccountAndStaysPrivate() throws Exception {
        String token = user();
        String other = user();
        long spending = category(token, "EXPENSE", "Home");
        long bank = openAccount(token, "{\"name\":\"HDFC\",\"type\":\"BANK\"}");
        Reply made = call("POST", "/recurring", token, "{\"name\":\"Rent\",\"type\":\"expense\",\"amount\":900,"
                + "\"categoryId\":" + spending + ",\"accountId\":" + bank + ",\"dayOfMonth\":5}");
        long rent = made.body().get("id").asLong();

        assertEquals(400, call("DELETE", "/accounts/" + bank, token, null).status());
        assertEquals(400, call("DELETE", "/categories/" + spending, token, null).status());
        assertEquals(404, call("DELETE", "/recurring/" + rent, other, null).status());
        assertEquals(404, call("POST", "/recurring", other, "{\"name\":\"X\",\"type\":\"expense\",\"amount\":1,"
                + "\"categoryId\":" + spending + ",\"accountId\":" + bank + ",\"dayOfMonth\":5}").status());
        assertEquals(204, call("DELETE", "/recurring/" + rent, token, null).status());
        assertEquals(204, call("DELETE", "/accounts/" + bank, token, null).status());
    }

    @Test
    void billsComingUpAreMailedOnce() throws Exception {
        String email = newEmail();
        String token = newAccount(email);
        switchEmails(token, true);
        long bill = instruct(token, category(token, "EXPENSE", "Home"), "");
        LocalDate due = LocalDate.now(clock).plusDays(2);
        jdbc.update("UPDATE recurring_transactions SET next_date = ? WHERE id = ?", java.sql.Date.valueOf(due), bill);

        notifications.queueBills();
        notifications.queueBills();
        notifications.sendQueuedEmails();

        verify(emailService, times(1)).sendEmail(eq(EmailKind.REMINDERS), eq(email), eq("Bills coming up"),
                org.mockito.ArgumentMatchers.contains("Rent"));
    }

    @Test
    void aCardBillComingUpIsMailedOnce() throws Exception {
        String email = newEmail();
        String token = newAccount(email);
        switchEmails(token, true);
        LocalDate today = LocalDate.now(clock);
        openAccount(token, "{\"name\":\"Blue card\",\"type\":\"CARD\",\"balance\":-4000,\"statementDay\":"
                + today.minusDays(2).getDayOfMonth() + ",\"dueDay\":" + today.plusDays(2).getDayOfMonth() + "}");

        notifications.queueBills();
        notifications.sendQueuedEmails();
        jdbc.update("DELETE FROM email_jobs WHERE profile_id = ?", idOf(email)); // as on the next day
        notifications.queueBills();
        notifications.sendQueuedEmails();

        verify(emailService, times(1)).sendEmail(eq(EmailKind.REMINDERS), eq(email), eq("Bills coming up"),
                org.mockito.ArgumentMatchers.contains("Blue card"));
    }

    @Test
    void lendingAndBorrowingMoveMoneyWithoutBeingSpending() throws Exception {
        String token = user();
        long cash = cash(token);
        assertEquals(204, call("PUT", "/accounts/" + cash, token, "{\"balance\":5000}").status());
        long ravi = openAccount(token, "{\"name\":\"Ravi\",\"type\":\"PERSON\",\"last4\":\"1234\"}");

        assertEquals(201, transfer(token, cash, ravi, "500", "").status()); // lent
        assertEquals(201, transfer(token, ravi, cash, "200", "").status()); // part of it back

        assertEquals("4700.00", balance(token, cash));
        assertEquals("300.00", balance(token, ravi)); // what is left, and together still 5,000
        for (JsonNode a : call("GET", "/accounts", token, null).body()) {
            if (a.get("id").asLong() == ravi) {
                assertTrue(a.get("last4").isNull()); // a person has no card
            }
        }
        assertEquals(400, call("POST", "/accounts/" + ravi + "/default", token, null).status());
        assertEquals(400, call("DELETE", "/accounts/" + ravi, token, null).status()); // still owes
        assertEquals(400, call("PUT", "/accounts/" + ravi, token, "{\"dueDate\":\"2027-02-30\"}").status());
    }

    @Test
    void moneyYouOweCountsBeforePaydayAndIsMailedOnce() throws Exception {
        String email = newEmail();
        String token = newAccount(email);
        switchEmails(token, true);
        long cash = cash(token);
        assertEquals(200, call("PUT", "/profile", token,
                "{\"payday\":" + LocalDate.now(clock).plusDays(10).getDayOfMonth() + "}").status());
        assertEquals(204, call("PUT", "/accounts/" + cash, token, "{\"balance\":5000}").status());
        String due = LocalDate.now(clock).plusDays(2).toString();
        long priya = openAccount(token, "{\"name\":\"Priya\",\"type\":\"PERSON\",\"dueDate\":\"" + due + "\"}");
        long ravi = openAccount(token, "{\"name\":\"Ravi\",\"type\":\"PERSON\",\"dueDate\":\"" + due + "\"}");
        assertEquals(201, transfer(token, priya, cash, "1000", "").status()); // borrowed
        assertEquals(201, transfer(token, cash, ravi, "400", "").status()); // lent: owed to you, never a bill

        JsonNode safe = call("GET", "/insights/safe-to-spend", token, null).body();
        assertEquals(5600, safe.get("money").asInt()); // not what Ravi owes
        assertEquals(1000, safe.get("bills").asInt());
        assertEquals("Pay back Priya", safe.get("due").get(0).get("name").asString());

        notifications.queueBills();
        notifications.sendQueuedEmails();
        jdbc.update("DELETE FROM email_jobs WHERE profile_id = ?", idOf(email)); // as on the next day
        notifications.queueBills();
        notifications.sendQueuedEmails();

        ArgumentCaptor<String> mail = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendEmail(eq(EmailKind.REMINDERS), eq(email), eq("Bills coming up"), mail.capture());
        assertTrue(mail.getValue().contains("Priya") && mail.getValue().contains("Money you owe"), mail.getValue());
        assertFalse(mail.getValue().contains("Ravi"), mail.getValue());

        // without a date it is not counted
        assertEquals(204, call("PUT", "/accounts/" + priya, token, "{\"dueDate\":\"\"}").status());
        assertEquals(0, call("GET", "/insights/safe-to-spend", token, null).body().get("bills").asInt());
    }

    @Test
    void aPayBackDateBelongsToOneDebtAndAClosedPersonComesBack() throws Exception {
        String email = newEmail();
        String token = newAccount(email);
        switchEmails(token, true);
        long cash = cash(token);
        String due = LocalDate.now(clock).plusDays(2).toString();
        String ravi = "{\"name\":\"Ravi\",\"type\":\"PERSON\",\"dueDate\":\"" + due + "\"}";
        long id = openAccount(token, ravi);

        transfer(token, id, cash, "500", ""); // borrowed, to be paid back by the date
        transfer(token, cash, id, "100", ""); // part of it: still the same debt
        assertEquals(due, person(token, id).get("dueDate").asString());
        // a repayment dated ahead has not happened
        transfer(token, cash, id, "400", ",\"date\":\"" + LocalDate.now(clock).plusDays(1) + "\"");
        assertEquals(1, accountService.billsComingUp(idOf(email), 3).size());
        assertEquals(due, person(token, id).get("dueDate").asString());
        jdbc.update("DELETE FROM transactions WHERE profile_id = ? AND date > ?", idOf(email),
                java.sql.Timestamp.valueOf(LocalDate.now(clock).atTime(23, 59, 59)));

        transfer(token, cash, id, "400", ""); // paid off
        assertTrue(person(token, id).get("dueDate").isNull());
        assertEquals(204, call("DELETE", "/accounts/" + id, token, null).status());
        assertEquals(id, openAccount(token, "{\"name\":\"ravi\",\"type\":\"PERSON\"}")); // the same Ravi
        assertFalse(person(token, id).get("archived").asBoolean());

        transfer(token, cash, id, "300", ""); // now he owes
        assertEquals(204, call("PUT", "/accounts/" + id, token, "{\"dueDate\":\"" + due + "\"}").status());
        transfer(token, id, cash, "900", ""); // and now you do: his date is not yours
        assertTrue(person(token, id).get("dueDate").isNull());
    }

    private JsonNode person(String token, long id) throws Exception {
        for (JsonNode a : call("GET", "/accounts", token, null).body()) {
            if (a.get("id").asLong() == id) {
                return a;
            }
        }
        throw new AssertionError("no account " + id);
    }

    private Reply changeInstruction(String token, long id, int day, String extra) throws Exception {
        JsonNode r = call("GET", "/recurring", token, null).body().get(0);
        return call("PUT", "/recurring/" + id, token, "{\"name\":\"Rent\",\"type\":\"expense\",\"amount\":900,\"categoryId\":"
                + r.get("categoryId").asLong() + ",\"accountId\":" + r.get("accountId").asLong() + ",\"dayOfMonth\":" + day + extra + "}");
    }

    @Test
    void changingTheDayNeverRecordsAMonthTwice() throws Exception {
        String token = user();
        long rent = instruct(token, category(token, "EXPENSE", "Home"), "");
        LocalDate first = dueSince(rent, 0);
        recurring.addDue();

        Reply changed = changeInstruction(token, rent, 28, "");
        recurring.addDue();

        assertEquals(first.plusMonths(1).withDayOfMonth(28).toString(), changed.body().get("nextDate").asString());
        assertEquals(1, entriesOf(token));
    }

    @Test
    void reopeningAnEndedInstructionDoesNotFillInTheTimeBetween() throws Exception {
        String token = user();
        long rent = instruct(token, category(token, "EXPENSE", "Home"), "");
        LocalDate due = dueSince(rent, 6);
        jdbc.update("UPDATE recurring_transactions SET end_date = ? WHERE id = ?", java.sql.Date.valueOf(due.minusDays(1)), rent);

        // renaming it is fine while it stays ended
        assertEquals(200, changeInstruction(token, rent, 1, ",\"endDate\":\"" + due.minusDays(1) + "\"").status());
        Reply reopened = changeInstruction(token, rent, 1, "");
        recurring.addDue();

        assertTrue(LocalDate.parse(reopened.body().get("nextDate").asString()).isAfter(LocalDate.now(clock)));
        assertEquals(0, entriesOf(token));
    }

    @Test
    void aWaitingBillCannotBePausedAway() throws Exception {
        String token = user();
        long bill = instruct(token, category(token, "EXPENSE", "Home"), ",\"askAmount\":true");
        dueSince(bill, 0);

        assertEquals(400, call("POST", "/recurring/" + bill + "/pause", token, null).status());
    }

    @Test
    void aBillAddedLaterOrLeftUnrecordedStillGetsItsReminder() throws Exception {
        String email = newEmail();
        String token = newAccount(email);
        switchEmails(token, true);
        long spending = category(token, "EXPENSE", "Home");
        long rent = instruct(token, spending, "");
        LocalDate soon = LocalDate.now(clock).plusDays(2);
        jdbc.update("UPDATE recurring_transactions SET next_date = ? WHERE id = ?", java.sql.Date.valueOf(soon), rent);
        notifications.queueBills();
        notifications.sendQueuedEmails();

        // a second bill for the same date, and one whose last month was never recorded
        long water = instruct(token, spending, "");
        jdbc.update("UPDATE recurring_transactions SET name = 'Water', next_date = ? WHERE id = ?", java.sql.Date.valueOf(soon), water);
        long power = instruct(token, spending, ",\"askAmount\":true");
        jdbc.update("UPDATE recurring_transactions SET name = 'Power', day_of_month = ?, next_date = ? WHERE id = ?",
                soon.getDayOfMonth(), java.sql.Date.valueOf(soon.minusMonths(1).minusDays(7)), power);
        jdbc.update("DELETE FROM email_jobs WHERE profile_id = ?", idOf(email)); // as on the next day
        notifications.queueBills();
        notifications.sendQueuedEmails();

        ArgumentCaptor<String> mail = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(2)).sendEmail(eq(EmailKind.REMINDERS), eq(email), eq("Bills coming up"), mail.capture());
        String second = mail.getAllValues().get(1);
        assertTrue(second.contains("Water") && second.contains("Power"), second);
        assertFalse(second.contains("Rent"), second);
    }

    @Test
    void safeToSpendCountsBillsAndSavingsButNotCards() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Home");
        assertTrue(call("GET", "/insights/safe-to-spend", token, null).body().get("payday").isNull());
        int payday = LocalDate.now(clock).plusDays(10).getDayOfMonth();
        assertEquals(200, call("PUT", "/profile", token, "{\"payday\":" + payday + ",\"monthlySavingsTarget\":5000}").status());
        assertEquals(204, call("PUT", "/accounts/" + cash(token), token, "{\"balance\":25000}").status());
        long savings = openAccount(token, "{\"name\":\"Savings\",\"type\":\"BANK\",\"inSafeToSpend\":false}");
        openAccount(token, "{\"name\":\"Card\",\"type\":\"CARD\",\"balance\":-900}");
        transfer(token, cash(token), savings, "2000", "");
        long bill = instruct(token, spending, "");
        jdbc.update("UPDATE recurring_transactions SET next_date = ? WHERE id = ?",
                java.sql.Date.valueOf(LocalDate.now(clock).plusDays(1)), bill);
        expense(token, spending, "300", null);

        JsonNode result = call("GET", "/insights/safe-to-spend", token, null).body();

        assertEquals(10, result.get("days").asInt());
        assertEquals(22700, result.get("money").asInt()); // not the savings, not the card
        assertEquals(900, result.get("bills").asInt());
        assertEquals(3000, result.get("keep").asInt()); // 2,000 of the 5,000 is already put away
        assertEquals(300, result.get("spentToday").asInt());
        assertEquals(1910, result.get("perDay").asInt()); // (23,000 - 900 - 3,000) / 10
        assertEquals(1610, result.get("leftToday").asInt());
    }

    @Test
    void safeToSpendIgnoresEntriesDatedAheadOtherAccountsBillsAndBillsAlreadyRecorded() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Home");
        long earning = category(token, "INCOME", "Pay");
        assertEquals(200, call("PUT", "/profile", token,
                "{\"payday\":" + LocalDate.now(clock).plusDays(10).getDayOfMonth() + "}").status());
        assertEquals(204, call("PUT", "/accounts/" + cash(token), token, "{\"balance\":25000}").status());
        long savings = openAccount(token, "{\"name\":\"Savings\",\"type\":\"BANK\",\"inSafeToSpend\":false}");
        String tomorrow = LocalDate.now(clock).plusDays(1).toString();
        assertEquals(201, call("POST", "/transactions", token, "{\"type\":\"income\",\"name\":\"Pay\",\"amount\":50000,"
                + "\"categoryId\":" + earning + ",\"date\":\"" + tomorrow + "\"}").status());
        expense(token, spending, "100", tomorrow);
        assertEquals(201, call("POST", "/transactions", token, "{\"type\":\"transfer\",\"name\":\"Later\",\"amount\":5000,"
                + "\"accountId\":" + cash(token) + ",\"toAccountId\":" + savings + ",\"date\":\"" + tomorrow + "\"}").status());
        long fromSavings = instruct(token, spending, ",\"accountId\":" + savings);
        jdbc.update("UPDATE recurring_transactions SET next_date = ? WHERE id = ?",
                java.sql.Date.valueOf(LocalDate.now(clock).plusDays(1)), fromSavings);
        long rent = instruct(token, spending, "");
        jdbc.update("UPDATE recurring_transactions SET next_date = ? WHERE id = ?",
                java.sql.Date.valueOf(LocalDate.now(clock)), rent);
        recurring.addDue();
        assertEquals(204, call("DELETE", "/recurring/" + rent, token, null).status());

        JsonNode result = call("GET", "/insights/safe-to-spend", token, null).body();

        assertEquals(24100, result.get("money").asInt()); // 25,000 less the 900 recorded today
        assertEquals(0, result.get("bills").asInt());
        assertEquals(0, result.get("spentToday").asInt()); // the recorded bill, though its instruction is gone
    }

    @Test
    void aPastedMessageFillsAnEntryThatIsSavedOnce() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Eating out");
        long bank = openAccount(token, "{\"name\":\"HDFC\",\"type\":\"BANK\",\"last4\":\"4321\"}");
        String pasted = "{\"text\":\"Rs.250.00 debited from A/c XX4321 on 23-12-26 to SWIGGY. UPI Ref 635712345678\"}";

        JsonNode draft = call("POST", "/messages/parse", token, pasted).body();
        assertEquals(bank, draft.get("accountId").asLong());
        assertEquals(250, draft.get("amount").asInt());
        assertTrue(draft.get("categoryId").isNull());
        assertEquals(0, entriesOf(token)); // reading saves nothing

        String entry = "{\"type\":\"expense\",\"name\":\"Dinner\",\"amount\":250,\"categoryId\":" + spending
                + ",\"accountId\":" + bank + ",\"referenceNo\":\"635712345678\",\"merchant\":\"Swiggy\"}";
        assertEquals(201, call("POST", "/transactions", token, entry).status());
        assertEquals(400, call("POST", "/transactions", token, entry).status());
        // the same number padded with zeros is the same payment; a refund under it is not
        assertEquals(400, call("POST", "/transactions", token, entry.replace("\"635712345678", "\"0000635712345678")).status());
        long earning = category(token, "INCOME", "Refunds");
        assertEquals(201, call("POST", "/transactions", token, entry.replace("\"expense\"", "\"income\"")
                .replace("\"categoryId\":" + spending, "\"categoryId\":" + earning)).status());
        JsonNode again = call("POST", "/messages/parse", token, pasted).body();
        assertTrue(again.get("alreadySaved").asBoolean());
        assertEquals(spending, again.get("categoryId").asLong()); // the shop's category is remembered
        assertEquals(400, call("POST", "/messages/parse", token, "{\"text\":\"OTP 1234 for Rs 250\"}").status());
        assertTrue(call("POST", "/messages/parse", user(), pasted).body().get("accountId").isNull());
    }

    @Test
    void aStatementShowsWhatIsNewAndAddsOnlyWhatIsPicked() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Statement things");
        long cash = cash(token);
        LocalDate day = LocalDate.now(clock).minusDays(10);
        expense(token, spending, "100", day.toString()); // the statement's first line, a day later
        expense(token, spending, "60", day.toString()); // two the same: which is which is for the person to say
        expense(token, spending, "60", day.toString());
        expense(token, spending, "75", day.toString(), ",\"referenceNo\":\"UTR75000001\"");
        String start = "{\"accountId\":" + cash + ",\"fileHash\":\"" + "a".repeat(64) + "\",\"columns\":\"0,1,2\"}";
        long id = call("POST", "/imports", token, start).body().get("id").asLong();
        String rows = "{\"rows\":["
                + "{\"line\":1,\"date\":\"" + day.plusDays(1) + "\",\"amount\":-100,\"description\":\"TEA\"},"
                + "{\"line\":2,\"date\":\"" + day + "\",\"amount\":-60,\"description\":\"AUTO\"},"
                + "{\"line\":3,\"date\":\"" + day.plusDays(8) + "\",\"amount\":-75,\"description\":\"LATE\",\"referenceNo\":\"UTR75000001\"},"
                + "{\"line\":4,\"date\":\"" + day + "\",\"amount\":-500,\"description\":\"CHEMIST\",\"referenceNo\":\"UTR50000001\"},"
                + "{\"line\":5,\"date\":\"" + day + "\",\"amount\":900,\"description\":\"REFUND\"}]}";
        assertEquals(204, call("POST", "/imports/" + id + "/rows", token, rows).status());
        assertEquals(204, call("POST", "/imports/" + id + "/rows", token, rows).status()); // sent again

        JsonNode found = call("GET", "/imports/" + id, token, null).body();
        assertEquals(5, found.size());
        assertEquals("MATCHED", found.get(0).get("status").asString());
        assertEquals("UNCLEAR", found.get(1).get("status").asString());
        assertEquals("MATCHED", found.get(2).get("status").asString());
        assertEquals("NEW", found.get(3).get("status").asString());
        assertEquals("NEW", found.get(4).get("status").asString());
        assertEquals("0,1,2", call("GET", "/accounts", token, null).body().get(0).get("importColumns").asString());

        String other = user();
        assertEquals(404, call("GET", "/imports/" + id, other, null).status());
        assertEquals(404, call("POST", "/imports/" + id + "/rows", other, rows).status());
        assertEquals(404, call("POST", "/imports", other, start).status());

        String matched = "{\"rows\":[{\"id\":" + found.get(3).get("id").asLong() + ",\"categoryId\":" + spending + "},"
                + "{\"id\":" + found.get(0).get("id").asLong() + ",\"categoryId\":" + spending + "}]}";
        int before = entriesOf(token);
        assertEquals(400, call("POST", "/imports/" + id + "/confirm", token, matched).status());
        assertEquals(before, entriesOf(token)); // all or none

        String picked = "{\"rows\":[{\"id\":" + found.get(3).get("id").asLong() + ",\"categoryId\":" + spending + "}]}";
        assertEquals(1, call("POST", "/imports/" + id + "/confirm", token, picked).body().get("added").asInt());
        assertEquals(before + 1, entriesOf(token));
        assertEquals(400, call("POST", "/imports/" + id + "/confirm", token, picked).status());
        assertEquals(400, call("POST", "/imports", token, start).status()); // the same file again
        assertEquals(before + 1, entriesOf(token));
    }

    @Test
    void aNumberAloneNeitherHidesARowNorCountsItTwice() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Statement things");
        long cash = cash(token);
        long bank = openAccount(token, "{\"name\":\"Bank\",\"type\":\"BANK\"}");
        LocalDate day = LocalDate.now(clock).minusDays(10);
        expense(token, spending, "500", day.toString(), ",\"referenceNo\":\"635712345678\"");
        transfer(token, cash, bank, "250", "");
        long id = startImport(token, cash, "b");
        String row = "{\"line\":%d,\"date\":\"" + day + "\",\"amount\":%s,\"referenceNo\":\"%s\"}";
        assertEquals(204, call("POST", "/imports/" + id + "/rows", token, "{\"rows\":["
                + row.formatted(1, "-500", "0000635712345678") + "," // padded, the same payment
                + row.formatted(2, "-5.90", "635712345678") + "," // its fee
                + row.formatted(3, "500", "635712345678") + "," // its reversal
                + row.formatted(4, "-500", "999999999999") + "]}").status()); // another number, same money

        JsonNode found = call("GET", "/imports/" + id, token, null).body();
        assertEquals("MATCHED", found.get(0).get("status").asString());
        assertEquals("UNCLEAR", found.get(1).get("status").asString());
        assertEquals("UNCLEAR", found.get(2).get("status").asString());
        assertEquals("NEW", found.get(3).get("status").asString()); // the one entry of 500 is taken
        String picked = "{\"rows\":[{\"id\":" + found.get(1).get("id").asLong() + ",\"categoryId\":" + spending + "}]}";
        assertEquals(1, call("POST", "/imports/" + id + "/confirm", token, picked).body().get("added").asInt());

        // the same money on the same day under another number is for the person to judge
        long next = startImport(token, cash, "c");
        assertEquals(204, call("POST", "/imports/" + next + "/rows", token,
                "{\"rows\":[" + row.formatted(1, "-500", "888888888888") + "]}").status());
        assertEquals("UNCLEAR", call("GET", "/imports/" + next, token, null).body().get(0).get("status").asString());
        assertEquals(400, call("POST", "/imports/" + next + "/rows", token,
                "{\"rows\":[{\"line\":2,\"date\":\"+999999999-01-01\",\"amount\":-1}]}").status());
    }

    @Test
    void aFileWithMoreRowsThanOneConfirmationCanAddIsRefused() throws Exception {
        String token = user();
        long id = startImport(token, cash(token), "d");
        for (int from = 0; from <= 1000; from += 100) {
            int start = from;
            String rows = IntStream.range(start, Math.min(start + 100, 1001))
                    .mapToObj(i -> "{\"line\":" + i + ",\"date\":\"" + LocalDate.now(clock) + "\",\"amount\":-1}")
                    .collect(Collectors.joining(",", "{\"rows\":[", "]}"));
            assertEquals(start < 1000 ? 204 : 400, call("POST", "/imports/" + id + "/rows", token, rows).status());
        }
    }

    private long startImport(String token, long account, String hash) throws Exception {
        return call("POST", "/imports", token, "{\"accountId\":" + account + ",\"fileHash\":\"" + hash.repeat(64) + "\"}")
                .body().get("id").asLong();
    }

    @Test
    void aPaymentThatComesRoundEachMonthIsSuggestedUntilDismissed() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Fun");
        LocalDate today = LocalDate.now(clock);
        for (int daysAgo : new int[]{65, 35, 5}) {
            expense(token, spending, "199", today.minusDays(daysAgo).toString(), ",\"name\":\"Spotify\"");
        }
        expense(token, spending, "199", today.minusDays(6).toString()); // "Lunch", once

        JsonNode found = call("GET", "/insights/subscriptions", token, null).body();
        assertEquals(1, found.size(), found.toString());
        assertEquals("Spotify", found.get(0).get("name").asString());
        assertEquals(2388, found.get(0).get("yearly").asInt());
        assertEquals(today.minusDays(5).plusMonths(1).toString(), found.get(0).get("next").asString());

        assertEquals(204, call("POST", "/insights/subscriptions/dismiss", token, "{\"name\":\"spotify\"}").status());
        assertEquals(0, call("GET", "/insights/subscriptions", token, null).body().size());
    }

    @Test
    void aCardBillIsWhatWasOwedAtTheStatementLessWhatWasPaidSince() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Home");
        assertEquals(204, call("PUT", "/accounts/" + cash(token), token, "{\"balance\":25000}").status());
        LocalDate today = LocalDate.now(clock);
        // the statement was made two days ago, and is due in five
        long card = openAccount(token, "{\"name\":\"Card\",\"type\":\"CARD\",\"statementDay\":" + today.minusDays(2).getDayOfMonth()
                + ",\"dueDay\":" + today.plusDays(5).getDayOfMonth() + "}");
        expense(token, spending, "5000", today.minusDays(3).toString(), ",\"accountId\":" + card);
        expense(token, spending, "700", today.toString(), ",\"accountId\":" + card); // for the next bill
        transfer(token, cash(token), card, "2000", "");
        assertEquals(204, call("PUT", "/accounts/" + card, token, "{\"minimumDue\":2250}").status());

        JsonNode bill = call("GET", "/accounts", token, null).body().valueStream()
                .filter(a -> a.get("id").asLong() == card).findFirst().orElseThrow().get("bill");
        assertEquals(3000, bill.get("unpaid").asInt()); // 5,000 less the 2,000 paid
        assertEquals(today.plusDays(5).toString(), bill.get("dueDate").asString());
        assertEquals(250, bill.get("minimumDue").asInt()); // 2,250 less the 2,000 already paid

        JsonNode forecast = call("GET", "/insights/cash-flow?days=7", token, null).body();
        assertEquals(23000, forecast.get("today").asInt());
        assertEquals(7, forecast.get("days").size());
        assertEquals(23000, forecast.get("days").get(3).get("balance").asInt());
        assertEquals(20000, forecast.get("days").get(4).get("balance").asInt()); // the bill, once
        assertEquals(20000, forecast.get("days").get(6).get("balance").asInt());
        assertEquals(400, call("GET", "/insights/cash-flow?days=8", token, null).status());

        assertEquals(200, call("PUT", "/profile", token,
                "{\"payday\":" + today.plusDays(10).getDayOfMonth() + "}").status());
        assertEquals(3000, call("GET", "/insights/safe-to-spend", token, null).body().get("bills").asInt());
    }

    @Test
    void theForecastTakesEachInstructionOnItsDates() throws Exception {
        String token = user();
        long rent = instruct(token, category(token, "EXPENSE", "Home"), "");
        dueSince(rent, 0); // this month's, due or overdue

        JsonNode days = call("GET", "/insights/cash-flow?days=90", token, null).body().get("days");

        assertEquals(-900, days.get(0).get("balance").asInt());
        // the overdue one, and the first of each of the months that begin within 90 days
        long firsts = days.valueStream().filter(d -> d.get("date").asString().endsWith("-01")).count();
        assertEquals(-900 * (1 + firsts), days.get(89).get("balance").asInt());
    }

    @Test
    void aSpendingCategoryCanHaveAMonthlyLimit() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Snacks");

        assertEquals(200, call("PUT", "/categories/" + spending, token, "{\"monthlyLimit\":1500}").status());
        assertEquals(1500, call("GET", "/categories/EXPENSE", token, null).body().valueStream()
                .filter(c -> c.get("id").asLong() == spending).findFirst().orElseThrow().get("monthlyLimit").asInt());
        assertEquals(400, call("PUT", "/categories/" + spending, token, "{\"monthlyLimit\":-1}").status());
        assertTrue(call("PUT", "/categories/" + spending, token, "{\"monthlyLimit\":0}").body().get("monthlyLimit").isNull());
        assertEquals(400, call("PUT", "/profile", token, "{\"payday\":32}").status());
    }

    @Test
    void aSearchCanBeSortedByAmount() throws Exception {
        String token = user();
        long spending = category(token, "EXPENSE", "Snacks");
        long earning = category(token, "INCOME", "Job");
        long bank = account(token, "Bank", "0");
        expense(token, spending, "30", null);
        expense(token, spending, "5", null);
        call("POST", "/transactions", token, "{\"type\":\"income\",\"name\":\"Pay\",\"amount\":20,\"categoryId\":" + earning + "}");
        transfer(token, bank, cash(token), "10", "");

        Reply sorted = call("POST", "/filter", token, "{\"sortField\":\"amount\",\"sortOrder\":\"asc\"}");

        List<Integer> amounts = new ArrayList<>();
        sorted.body().forEach(t -> amounts.add(t.get("amount").asInt()));
        assertEquals(List.of(5, 10, 20, 30), amounts);
        assertEquals(400, call("POST", "/filter", token, "{\"sortField\":\"profile\"}").status());
    }

    @Test
    void theSingleSwitchOfAnAlreadyOpenPageStillSetsBoth() throws Exception {
        String token = newAccount(newEmail());

        JsonNode answered = call("PUT", "/profile", token, "{\"emailsEnabled\":true}").body();

        assertTrue(answered.get("remindersEnabled").asBoolean());
        assertTrue(answered.get("reportsEnabled").asBoolean());
        assertNull(answered.get("emailsEnabled"));
    }

    Reply switchEmails(String token, boolean on) throws Exception {
        return call("PUT", "/profile", token, "{\"remindersEnabled\":" + on + ",\"reportsEnabled\":" + on + "}");
    }

    @Test
    void turningEmailsBackOnLiftsBrevosBlockOnce() throws Exception {
        String token = user();
        String email = call("GET", "/profile", token, null).body().get("email").asString();
        brevoEvent("test-webhook-token", "unsubscribed", email, "REMINDERS");

        assertTrue(switchEmails(token, true).body().get("remindersEnabled").asBoolean());
        switchEmails(token, true);
        call("PUT", "/profile/update-name", token, "{\"fullName\":\"New Name\"}");
        switchEmails(token, false);

        verify(emailService, times(1)).unblock(email);
    }

    @Test
    void emailsStayOffWhenBrevoCannotLiftItsBlock() throws Exception {
        String token = user();
        switchEmails(token, false);
        doThrow(new EmailException("Could not turn the emails on.")).when(emailService).unblock(any());

        assertEquals(503, switchEmails(token, true).status());

        assertFalse(call("GET", "/profile", token, null).body().get("remindersEnabled").asBoolean());
    }
}
