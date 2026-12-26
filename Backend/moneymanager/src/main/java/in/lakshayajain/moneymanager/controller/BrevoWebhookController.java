package in.lakshayajain.moneymanager.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import in.lakshayajain.moneymanager.service.EmailKind;
import in.lakshayajain.moneymanager.service.ProfileService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Brevo calls this when somebody presses the Unsubscribe button of their mail app, which never reaches our own link. */
@RestController
public class BrevoWebhookController {

    private final ProfileService profileService;
    private final byte[] token;

    public BrevoWebhookController(ProfileService profileService, @Value("${brevo.webhook.token:}") String token) {
        this.profileService = profileService;
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    /** The event does not name the sender, so the label added by BrevoEmailService says which mail it was. */
    public record Event(String event, String email, @JsonProperty("X-Mailin-custom") String kind) {
    }

    @PostMapping("/brevo/events")
    public ResponseEntity<Void> receive(@RequestHeader(name = "X-Webhook-Token", defaultValue = "") String sent,
                                        @RequestBody Event event) {
        if (token.length == 0 || !MessageDigest.isEqual(token, sent.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if ("unsubscribed".equals(event.event()) && EmailKind.REMINDERS.name().equals(event.kind())
                && event.email() != null) {
            profileService.turnEmailsOff(event.email());
        }
        return ResponseEntity.noContent().build();
    }
}
