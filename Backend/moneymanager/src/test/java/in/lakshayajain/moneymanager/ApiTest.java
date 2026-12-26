package in.lakshayajain.moneymanager;

import in.lakshayajain.moneymanager.dto.AuthDTO;
import in.lakshayajain.moneymanager.exception.BaseException;
import in.lakshayajain.moneymanager.service.EmailKind;
import in.lakshayajain.moneymanager.service.EmailService;
import in.lakshayajain.moneymanager.service.ProfileService;
import static org.junit.jupiter.api.Assertions.assertThrows;
import in.lakshayajain.moneymanager.service.NotificationService;
import org.mockito.ArgumentCaptor;
import java.time.LocalDate;
import java.time.ZoneId;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    ProfileService profiles;
    @MockitoBean
    EmailService emailService;
    @LocalServerPort
    int port;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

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

    /** Registers, activates and signs in; returns the token. */
    String user() throws Exception {
        String email = newEmail();
        assertEquals(201, register(email, "").status());
        String activation = jdbc.queryForObject("SELECT activation_token FROM profile WHERE email = ?", String.class, email);
        assertEquals(200, call("GET", "/activate?token=" + activation, null, null).status());
        return login(email, "secret123").body().get("token").asString();
    }

    @Test
    void migrationsMatchTheEntitiesAndAddTheIndexes() {
        Integer indexes = jdbc.queryForObject("""
                SELECT count(*) FROM pg_indexes WHERE indexname IN ('idx_incomes_profile_date', 'idx_expenses_profile_date',
                'idx_incomes_category', 'idx_expenses_category', 'idx_categories_profile_type', 'uq_category_name')""",
                Integer.class);
        assertEquals(6, indexes);
    }

    @Test
    void signingUpWithAnExistingIdCannotTouchThatAccount() throws Exception {
        String victim = newEmail();
        long id = register(victim, "").body().get("id").asLong();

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
        assertEquals(403, login(email, "secret123").status(), "right password, not yet activated");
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

        assertEquals(404, call("GET", "/activate?token=" + token, null, null).status());
    }

    long category(String token, String type, String name) throws Exception {
        Reply reply = call("POST", "/categories", token, "{\"name\":\"" + name + "\",\"type\":\"" + type + "\"}");
        assertEquals(201, reply.status(), String.valueOf(reply.body()));
        return reply.body().get("id").asLong();
    }

    Reply expense(String token, long category, String amount, String date) throws Exception {
        return call("POST", "/expenses", token, "{\"name\":\"Lunch\",\"amount\":" + amount + ",\"categoryId\":" + category
                + (date == null ? "" : ",\"date\":\"" + date + "\"") + "}");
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
    void anotherUserCannotTouchMyEntries() throws Exception {
        String mine = user();
        String theirs = user();
        long id = expense(mine, category(mine, "EXPENSE", "Snacks"), "10", null).body().get("id").asLong();

        assertEquals(403, call("PUT", "/expenses/" + id, theirs, "{\"name\":\"hacked\"}").status());
        assertEquals(403, call("DELETE", "/expenses/" + id, theirs, null).status());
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
    void dashboardGroupsSpendingByCategoryAndHealthChecksTheDatabase() throws Exception {
        String token = user();
        long category = category(token, "EXPENSE", "Snacks");
        expense(token, category, "10", null);
        expense(token, category, "15", null);

        Reply dashboard = call("GET", "/dashboard", token, null);

        assertEquals("Snacks", dashboard.body().get("expenseByCategory").get(0).get("name").asString());
        assertEquals(25, dashboard.body().get("expenseByCategory").get(0).get("amount").asInt());
        assertEquals("UP", call("GET", "/health", null, null).body().get("status").asString());
    }

    @Autowired
    NotificationService notifications;

    @Test
    void theReportEscapesNamesIsSentOnceAndCanBeUnsubscribed() throws Exception {
        jdbc.update("UPDATE profile SET emails_enabled = FALSE");
        String token = user();
        long id = call("GET", "/profile", token, null).body().get("id").asLong();
        long category = category(token, "EXPENSE", "Snacks");
        String yesterday = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(1).toString();
        call("POST", "/expenses", token, "{\"name\":\"<b>tea</b>\",\"amount\":5,\"categoryId\":" + category
                + ",\"date\":\"" + yesterday + "T23:30:00\"}");

        notifications.queueReports();
        notifications.queueReports();
        notifications.sendQueuedEmails();
        notifications.sendQueuedEmails();

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendEmailWithAttachment(eq(EmailKind.REMINDERS), any(), any(), body.capture(), any(), any());
        assertTrue(body.getValue().contains("&lt;b&gt;tea"));
        assertTrue(body.getValue().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ")
                .contains("Money in \u20B90 Money out \u20B95 Difference -\u20B95"));

        String link = body.getValue().substring(body.getValue().indexOf("unsubscribe?token=") + 18);
        String unsubscribe = link.substring(0, link.indexOf('"'));
        assertEquals(200, call("POST", "/unsubscribe", null, "{\"token\":\"" + unsubscribe + "\"}").status());
        assertEquals(400, call("POST", "/unsubscribe", null, "{\"token\":\"" + id + ".forged\"}").status());
        assertEquals(false, jdbc.queryForObject("SELECT emails_enabled FROM profile WHERE id = ?", Boolean.class, id));
    }

    @Test
    void mailToAnUnprovenAddressDoesNotRepeatTheTypedName() throws Exception {
        String email = newEmail();
        assertEquals(201, call("POST", "/register", null, "{\"fullName\":\"visit evil.example\",\"email\":\""
                + email + "\",\"password\":\"secret123\"}").status());
        call("POST", "/forgot-password", null, "{\"email\":\"" + email + "\"}");

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(2)).sendEmail(eq(email), any(), body.capture());
        body.getAllValues().forEach(html -> assertFalse(html.contains("evil.example")));
    }

    @Test
    void aFailedEmailIsKeptForAnotherTry() throws Exception {
        jdbc.update("UPDATE profile SET emails_enabled = FALSE");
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
        assertTrue(call("GET", "/v3/api-docs", null, null).body().get("paths").has("/expenses"));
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
            assertEquals(201, call("POST", "/expenses", token,
                    "{\"name\":\"Tea\",\"amount\":10,\"categoryId\":" + category + "}").status());
        }
        String brokenEmail = call("GET", "/profile", broken, null).body().get("email").asString();
        String fineEmail = call("GET", "/profile", fine, null).body().get("email").asString();
        jdbc.execute("ALTER TABLE tbl_categories DROP CONSTRAINT chk_category_type");
        jdbc.update("UPDATE tbl_categories SET type = 'broken' WHERE id IN "
                + "(SELECT e.category_id FROM tbl_expenses e JOIN profile p ON p.id = e.profile_id WHERE p.email = ?)",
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

        assertFalse(call("GET", "/profile", token, null).body().get("emailsEnabled").asBoolean());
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

        assertTrue(call("GET", "/profile", token, null).body().get("emailsEnabled").asBoolean());
    }

    @Test
    void aStrangerCannotUnsubscribeSomeoneThroughTheWebhook() throws Exception {
        String token = user();
        String email = call("GET", "/profile", token, null).body().get("email").asString();

        assertEquals(401, brevoEvent(null, "unsubscribed", email, "REMINDERS"));
        assertEquals(401, brevoEvent("", "unsubscribed", email, "REMINDERS"));
        assertEquals(401, brevoEvent("wrong", "unsubscribed", email, "REMINDERS"));

        assertTrue(call("GET", "/profile", token, null).body().get("emailsEnabled").asBoolean());
    }
}
