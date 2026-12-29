package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.exception.EmailException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriUtils;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class BrevoEmailService {

    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    private static final String BREVO_BLOCKED_URL = "https://api.brevo.com/v3/smtp/blockedContacts/";

    @Value("${brevo.api.key:}")
    private String apiKey;

    @Value("${brevo.sender.email:}")
    private String senderEmail;

    @Value("${brevo.sender.reminders:}")
    private String reminderSenderEmail;

    @Value("${brevo.sender.reports:}")
    private String reportSenderEmail;

    @Value("${brevo.sender.name:Money Manager}")
    private String senderName;

    private final RestTemplate restTemplate = buildRestTemplate();

    private static RestTemplate buildRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(10_000);
        return new RestTemplate(factory);
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank()
                && senderEmail != null && !senderEmail.isBlank();
    }

    /** Falls back to the account address while a separate one is not set. */
    private String senderFor(EmailKind kind) {
        String separate = switch (kind) {
            case ACCOUNT -> senderEmail;
            case REMINDERS -> reminderSenderEmail;
            case REPORTS -> reportSenderEmail;
        };
        return separate.isBlank() ? senderEmail : separate;
    }

    public void sendEmail(EmailKind kind, String to, String subject, String body) {
        if (!isConfigured()) {
            throw new EmailException("Brevo API is not configured. Please set BREVO_API_KEY and BREVO_SENDER_EMAIL.");
        }

        Map<String, Object> payload = Map.of(
                "sender",      Map.of("name", senderName, "email", senderFor(kind)),
                "headers",     Map.of("X-Mailin-custom", kind.name()), // comes back in webhook events
                "to",          List.of(Map.of("email", to)),
                "subject",     subject,
                "htmlContent", body
        );

        sendToBrevo(payload, to);
    }

    public void sendEmailWithAttachment(EmailKind kind, String to, String subject, String body,
                                        byte[] attachment, String filename) {
        if (!isConfigured()) {
            throw new EmailException("Brevo API is not configured. Please set BREVO_API_KEY and BREVO_SENDER_EMAIL.");
        }

        String base64Content = Base64.getEncoder().encodeToString(attachment);

        Map<String, Object> payload = Map.of(
                "sender",      Map.of("name", senderName, "email", senderFor(kind)),
                "headers",     Map.of("X-Mailin-custom", kind.name()), // comes back in webhook events
                "to",          List.of(Map.of("email", to)),
                "subject",     subject,
                "htmlContent", body,
                "attachment",  List.of(Map.of(
                        "content", base64Content,
                        "name",    filename
                ))
        );

        sendToBrevo(payload, to);
    }

    /** Brevo keeps dropping mail to somebody who unsubscribed in their mail app until it is told to stop. */
    public void unblock(String email) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("api-key", apiKey);
        URI address = URI.create(BREVO_BLOCKED_URL + UriUtils.encode(email, StandardCharsets.UTF_8));
        try {
            restTemplate.exchange(address, HttpMethod.DELETE, new HttpEntity<>(headers), Void.class);
        } catch (HttpClientErrorException.NotFound e) {
            log.debug("Brevo was not blocking this address");
        } catch (RestClientException e) {
            log.error("Brevo could not lift a block: {}", e.getMessage());
            throw new EmailException("Could not turn the emails on. Please try again in a few minutes.");
        }
    }

    private void sendToBrevo(Map<String, Object> payload, String recipient) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("api-key", apiKey);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(
                    BREVO_API_URL, request, String.class);

            if (!response.getStatusCode().is2xxSuccessful()) {
                log.error("Brevo API returned non-2xx status: {} body: {}",
                        response.getStatusCode(), response.getBody());
                throw new EmailException(
                        "Failed to send email to '" + recipient + "'. Brevo API returned: "
                                + response.getStatusCode());
            }

            log.info("Email sent successfully to {} via Brevo API", recipient);

        } catch (EmailException e) {
            throw e;
        } catch (Exception e) {
            log.error("Brevo API call failed for recipient {}: {}", recipient, e.getMessage(), e);
            throw new EmailException(
                    "Failed to send email to '" + recipient + "'. Error: " + e.getMessage(), e);
        }
    }
}