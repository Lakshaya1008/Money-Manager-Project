package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.exception.EmailException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;
    private final BrevoEmailService brevoEmailService;

    @Value("${spring.mail.properties.mail.smtp.from:}")
    private String fromEmail;

    @Value("${email.use.api:true}")
    private boolean useApiByDefault;

    /** Account mail: activation, password reset and sign-up notices. */
    public void sendEmail(String to, String subject, String body) {
        sendEmail(EmailKind.ACCOUNT, to, subject, body);
    }

    public void sendEmail(EmailKind kind, String to, String subject, String body) {
        if (useApiByDefault && brevoEmailService.isConfigured()) {
            try {
                brevoEmailService.sendEmail(kind, to, subject, body);
                return;
            } catch (Exception e) {
                log.warn("Brevo API failed for plain email, falling back to SMTP: {}", e.getMessage());
            }
        }

        sendBySmtp(to, subject, body, null, null);
    }

    public void sendEmailWithAttachment(EmailKind kind, String to, String subject, String body,
                                        byte[] attachment, String filename) {
        if (useApiByDefault && brevoEmailService.isConfigured()) {
            try {
                brevoEmailService.sendEmailWithAttachment(kind, to, subject, body, attachment, filename);
                log.info("Attachment email sent via Brevo API to {}", to);
                return;
            } catch (Exception e) {
                log.warn("Brevo API failed for attachment email, falling back to SMTP: {}", e.getMessage());
            }
        }

        sendBySmtp(to, subject, body, attachment, filename);
    }

    /** Lets mail reach somebody again who unsubscribed in their mail app. Only Brevo keeps such a list. */
    public void unblock(String email) {
        if (useApiByDefault && brevoEmailService.isConfigured()) {
            brevoEmailService.unblock(email);
        }
    }

    private void sendBySmtp(String to, String subject, String body, byte[] attachment, String filename) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, attachment != null, "UTF-8");
            helper.setFrom(fromEmail);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body, true); // the bodies are HTML
            if (attachment != null) {
                helper.addAttachment(filename, new ByteArrayResource(attachment));
            }
            mailSender.send(message);
            log.info("Email sent via SMTP to {}", to);
        } catch (MessagingException | MailException e) {
            log.error("SMTP also failed for {}: {}", to, e.getMessage());
            throw new EmailException("Failed to send email to '" + to + "'. Please try again later.");
        }
    }
}
