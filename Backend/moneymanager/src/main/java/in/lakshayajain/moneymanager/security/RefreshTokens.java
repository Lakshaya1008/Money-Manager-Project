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

/**
 * The long-lived half of a sign-in. Using a token issues the next. The used one still works for a minute,
 * so that an answer lost on the way does not sign the person out.
 */
@Component
@RequiredArgsConstructor
public class RefreshTokens {

    public static final Duration LIFE = Duration.ofDays(30);
    public static final Duration GRACE = Duration.ofMinutes(1);

    /** Whose token it was, and the account's token version at the moment it was used. */
    public record Used(long profileId, int tokenVersion) {
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public String issue(ProfileEntity profile) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        LocalDateTime now = LocalDateTime.now(clock);
        jdbc.update("DELETE FROM refresh_tokens WHERE expires_at < ? OR used_at < ?", now, now.minus(GRACE));
        jdbc.update("INSERT INTO refresh_tokens (token_hash, profile_id, token_version, expires_at) VALUES (?, ?, ?, ?)",
                Hashes.sha256(token), profile.getId(), profile.getTokenVersion(), now.plus(LIFE));
        return token;
    }

    /** Marks the token used and answers whose it was; nothing for one that no longer works. */
    public Optional<Used> use(String token) {
        LocalDateTime now = LocalDateTime.now(clock);
        return jdbc.query("""
                UPDATE refresh_tokens r SET used_at = COALESCE(r.used_at, ?) FROM profile p
                WHERE r.token_hash = ? AND r.expires_at > ? AND (r.used_at IS NULL OR r.used_at > ?)
                  AND p.id = r.profile_id AND p.token_version = r.token_version
                RETURNING r.profile_id, r.token_version""",
                (row, n) -> new Used(row.getLong(1), row.getInt(2)),
                now, Hashes.sha256(token), now, now.minus(GRACE))
                .stream().findFirst();
    }

    public void forget(String token) {
        jdbc.update("DELETE FROM refresh_tokens WHERE token_hash = ?", Hashes.sha256(token));
    }
}
