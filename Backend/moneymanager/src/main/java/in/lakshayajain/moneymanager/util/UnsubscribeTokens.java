package in.lakshayajain.moneymanager.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

/** A signed "stop emailing this profile" link that works without signing in. */
@Component
public class UnsubscribeTokens {

    private final byte[] key;

    public UnsubscribeTokens(@Value("${jwt.secret}") String secret) {
        this.key = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String create(long profileId) {
        return profileId + "." + sign(profileId);
    }

    public Optional<Long> verify(String token) {
        if (token == null || !token.matches("\\d{1,18}\\.[0-9a-f]{64}")) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        long id = Long.parseLong(parts[0]);
        boolean valid = MessageDigest.isEqual(sign(id).getBytes(StandardCharsets.UTF_8),
                parts[1].getBytes(StandardCharsets.UTF_8));
        return valid ? Optional.of(id) : Optional.empty();
    }

    private String sign(long profileId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(("unsubscribe:" + profileId).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
