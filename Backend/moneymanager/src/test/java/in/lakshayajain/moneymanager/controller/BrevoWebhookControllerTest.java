package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.service.ProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class BrevoWebhookControllerTest {

    @Test
    void withoutATokenInTheSettingsNobodyIsLetIn() {
        ProfileService profiles = mock(ProfileService.class);
        BrevoWebhookController controller = new BrevoWebhookController(profiles, "");
        var event = new BrevoWebhookController.Event("unsubscribed", "a@example.com", "REMINDERS");

        assertEquals(HttpStatus.UNAUTHORIZED, controller.receive("", event).getStatusCode());
        verifyNoInteractions(profiles);
    }
}
