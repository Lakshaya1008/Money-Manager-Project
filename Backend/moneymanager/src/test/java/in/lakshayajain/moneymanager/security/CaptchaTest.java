package in.lakshayajain.moneymanager.security;

import in.lakshayajain.moneymanager.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CaptchaTest {

    @Test
    void isOffWithoutASecret() {
        new Captcha("").check(null, "1.2.3.4");
    }

    @Test
    void letsInOnlyWhatCloudflareAccepts() {
        Captcha captcha = new Captcha("secret");
        MockRestServiceServer server = MockRestServiceServer
                .bindTo((RestTemplate) ReflectionTestUtils.getField(captcha, "http")).build();
        String url = "https://challenges.cloudflare.com/turnstile/v0/siteverify";
        server.expect(requestTo(url)).andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withSuccess("{\"success\":false}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withServerError());

        captcha.check("good", "1.2.3.4");
        assertThrows(ValidationException.class, () -> captcha.check("bad", "1.2.3.4"));
        assertThrows(ValidationException.class, () -> captcha.check("any", "1.2.3.4"));
        assertThrows(ValidationException.class, () -> captcha.check(null, "1.2.3.4"));
        server.verify();
    }
}
