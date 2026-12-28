package in.lakshayajain.moneymanager.security;

import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.service.ProfileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/** Cloudflare Turnstile check on the forms that send email. Off until TURNSTILE_SECRET_KEY is set. */
@Slf4j
@Component
public class Captcha {

    private final String secret;
    private final RestTemplate http;
    private final RateLimiter rateLimiter;

    public Captcha(@Value("${turnstile.secret:}") String secret, RateLimiter rateLimiter) {
        this.secret = secret;
        this.rateLimiter = rateLimiter;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(5000);
        this.http = new RestTemplate(factory);
    }

    public void check(String token, String ip) {
        if (secret.isBlank()) {
            return;
        }
        // counted before asking Cloudflare, so junk tokens cannot make the server call it without end
        if (!rateLimiter.tryAcquire("captcha:" + ip, 30)) {
            throw ProfileService.tooManyRequests();
        }
        if (token != null && !token.isBlank()) {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("secret", secret);
            form.add("response", token);
            try {
                Map<?, ?> answer = http.postForObject(
                        "https://challenges.cloudflare.com/turnstile/v0/siteverify", form, Map.class);
                if (answer != null && Boolean.TRUE.equals(answer.get("success"))) {
                    return;
                }
                // says why: a wrong secret or a domain not on the widget would otherwise refuse everyone silently
                log.warn("Turnstile refused a token: {}", answer == null ? "no answer" : answer.get("error-codes"));
            } catch (RestClientException e) {
                log.warn("Could not reach Turnstile: {}", e.getMessage());
            }
        }
        throw new ValidationException("captcha", "Please complete the \"are you human\" check and try again.");
    }
}
