package in.lakshayajain.moneymanager.security;

import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.util.Hashes;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

/** The long-lived half of a sign-in. Each token works once: using it issues the next. */
@Component
@RequiredArgsConstructor
public class RefreshTokens {

    public static final Duration LIFE = Duration.ofDays(30);

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public String issue(ProfileEntity profile) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        LocalDateTime now = LocalDateTime.now(clock);
        jdbc.update("DELETE FROM refresh_tokens WHERE expires_at < ?", now);
        jdbc.update("INSERT INTO refresh_tokens (token_hash, profile_id, token_version, expires_at) VALUES (?, ?, ?, ?)",
                Hashes.sha256(token), profile.getId(), profile.getTokenVersion(), now.plus(LIFE));
        return token;
    }

    /** Uses the token up and answers whose it was. One statement, so two uses at once cannot both succeed. */
    public Optional<Long> use(String token) {
        return jdbc.queryForList("""
                DELETE FROM refresh_tokens r USING profile p
                WHERE r.token_hash = ? AND r.expires_at > ?
                  AND p.id = r.profile_id AND p.token_version = r.token_version
                RETURNING r.profile_id""", Long.class, Hashes.sha256(token), LocalDateTime.now(clock))
                .stream().findFirst();
    }

    public void forget(String token) {
        jdbc.update("DELETE FROM refresh_tokens WHERE token_hash = ?", Hashes.sha256(token));
    }
}
