package in.lakshayajain.moneymanager.util;

import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtUtilTest {

    @Test
    void anEmptyOrShortSecretStopsStartup() {
        for (String secret : new String[]{"", "too-short"}) {
            JwtUtil jwt = new JwtUtil();
            ReflectionTestUtils.setField(jwt, "secret", secret);
            assertThrows(WeakKeyException.class, jwt::refusePublishedSecrets);
        }
    }
}
