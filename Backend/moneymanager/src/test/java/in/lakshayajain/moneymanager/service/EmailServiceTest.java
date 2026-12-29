package in.lakshayajain.moneymanager.service;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailServiceTest {

    private final BrevoEmailService brevo = mock(BrevoEmailService.class);
    private final EmailService emails = new EmailService(mock(JavaMailSender.class), brevo);

    private void unblock(boolean useBrevo, boolean configured) {
        ReflectionTestUtils.setField(emails, "useApiByDefault", useBrevo);
        when(brevo.isConfigured()).thenReturn(configured);
        emails.unblock("a@example.com");
    }

    @Test
    void theSwitchWorksWithoutBrevo() {
        unblock(true, false);
        unblock(false, true);

        verify(brevo, never()).unblock("a@example.com");
    }

    @Test
    void withBrevoTheBlockIsLifted() {
        unblock(true, true);

        verify(brevo).unblock("a@example.com");
    }
}
