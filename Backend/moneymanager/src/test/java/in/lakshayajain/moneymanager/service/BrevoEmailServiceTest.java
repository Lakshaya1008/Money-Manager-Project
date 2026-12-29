package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.exception.EmailException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Looks at the request that would reach Brevo. */
class BrevoEmailServiceTest {

    private final BrevoEmailService brevo = new BrevoEmailService();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(
            (RestTemplate) ReflectionTestUtils.getField(brevo, "restTemplate")).build();

    BrevoEmailServiceTest() {
        ReflectionTestUtils.setField(brevo, "apiKey", "key");
        ReflectionTestUtils.setField(brevo, "senderName", "Money Manager");
        ReflectionTestUtils.setField(brevo, "senderEmail", "noreply@example.com");
        ReflectionTestUtils.setField(brevo, "reminderSenderEmail", "reminders@example.com");
        ReflectionTestUtils.setField(brevo, "reportSenderEmail", "reports@example.com");
    }

    private void expect(String sender, String label) {
        server.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(jsonPath("$.sender.email").value(sender))
                .andExpect(jsonPath("$.headers['X-Mailin-custom']").value(label))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    }

    @Test
    void eachKindOfMailHasItsOwnAddressAndLabel() {
        expect("noreply@example.com", "ACCOUNT");
        expect("reminders@example.com", "REMINDERS");
        expect("reminders@example.com", "REMINDERS");
        expect("reports@example.com", "REPORTS");

        brevo.sendEmail(EmailKind.ACCOUNT, "a@example.com", "Reset", "body");
        brevo.sendEmail(EmailKind.REMINDERS, "a@example.com", "Reminder", "body");
        brevo.sendEmailWithAttachment(EmailKind.REMINDERS, "a@example.com", "Report", "body", new byte[1], "a.xlsx");
        brevo.sendEmailWithAttachment(EmailKind.REPORTS, "a@example.com", "Excel", "body", new byte[1], "a.xlsx");

        server.verify();
    }

    @Test
    void mailStillGoesOutBeforeTheNewAddressesAreSet() {
        ReflectionTestUtils.setField(brevo, "reminderSenderEmail", "");
        ReflectionTestUtils.setField(brevo, "reportSenderEmail", "");
        expect("noreply@example.com", "REMINDERS");
        expect("noreply@example.com", "REPORTS");

        brevo.sendEmail(EmailKind.REMINDERS, "a@example.com", "Reminder", "body");
        brevo.sendEmailWithAttachment(EmailKind.REPORTS, "a@example.com", "Excel", "body", new byte[1], "a.xlsx");

        server.verify();
    }

    private void expectUnblock(String email, HttpStatus answer) {
        server.expect(requestTo("https://api.brevo.com/v3/smtp/blockedContacts/" + email))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(header("api-key", "key"))
                .andRespond(withStatus(answer));
    }

    @Test
    void unblockingAsksBrevoForExactlyThatAddress() {
        // a bare + in an address can be read as a space
        expectUnblock("a%2Bb%40example.com", HttpStatus.NO_CONTENT);

        brevo.unblock("a+b@example.com");

        server.verify();
    }

    @Test
    void anAddressThatWasNeverBlockedIsFine() {
        expectUnblock("a%40example.com", HttpStatus.NOT_FOUND);

        brevo.unblock("a@example.com");

        server.verify();
    }

    @Test
    void anyOtherAnswerToUnblockingIsAnError() {
        expectUnblock("a%40example.com", HttpStatus.UNAUTHORIZED);

        assertThrows(EmailException.class, () -> brevo.unblock("a@example.com"));
    }
}
