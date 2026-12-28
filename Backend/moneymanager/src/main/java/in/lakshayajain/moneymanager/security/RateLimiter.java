package in.lakshayajain.moneymanager.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts attempts per key in 15 minute, one hour or one day windows. The short ones are kept in memory, per server
 * instance, and start again after a restart. Daily allowances are kept in the database so a restart keeps them.
 */
@Component
public class RateLimiter {

    private static final long WINDOW_MILLIS = Duration.ofMinutes(15).toMillis();

    private record Window(long start, long length, int count) {
        boolean over(long now) {
            return now - start >= length;
        }
    }

    private static final long DAY_MILLIS = Duration.ofDays(1).toMillis();

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final JdbcTemplate jdbc;
    private volatile long lastCleanup;

    public RateLimiter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Records one attempt and says whether it is still within the limit. */
    public boolean tryAcquire(String key, int limit) {
        return tryAcquire(key, limit, WINDOW_MILLIS);
    }

    public boolean tryAcquireHourly(String key, int limit) {
        return tryAcquire(key, limit, Duration.ofHours(1).toMillis());
    }

    /** A daily allowance. */
    public boolean tryAcquireDaily(String key, int limit) {
        long now = System.currentTimeMillis();
        long expired = now - DAY_MILLIS;
        if (now - lastCleanup > DAY_MILLIS) {
            lastCleanup = now;
            jdbc.update("DELETE FROM rate_limit WHERE window_start <= ?", expired);
        }
        Integer attempts = jdbc.queryForObject("""
                INSERT INTO rate_limit AS r (limit_key, window_start, attempts) VALUES (?, ?, 1)
                ON CONFLICT (limit_key) DO UPDATE SET
                    attempts = CASE WHEN r.window_start <= ? THEN 1 ELSE r.attempts + 1 END,
                    window_start = CASE WHEN r.window_start <= ? THEN EXCLUDED.window_start ELSE r.window_start END
                RETURNING attempts""", Integer.class, stored(key), now, expired, expired);
        return attempts != null && attempts <= limit;
    }

    // "to:someone@example.com" is stored as "to:<hash>": readable enough to reset by kind, and no address in plain text.
    // Not a secret: someone reading the table can still test a guessed address against it.
    private static String stored(String key) {
        int colon = key.indexOf(':') + 1;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(key.substring(colon).getBytes(StandardCharsets.UTF_8));
            return key.substring(0, colon) + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean tryAcquire(String key, int limit, long length) {
        long now = System.currentTimeMillis();
        if (windows.size() > 10_000) {
            windows.values().removeIf(w -> w.over(now));
        }
        Window window = windows.merge(key, new Window(now, length, 1), (old, fresh) ->
                old.over(now) ? fresh : new Window(old.start(), length, old.count() + 1));
        return window.count() <= limit;
    }

    public void reset(String key) {
        windows.remove(key);
    }

    public void resetPrefix(String prefix) {
        windows.keySet().removeIf(key -> key.startsWith(prefix));
        jdbc.update("DELETE FROM rate_limit WHERE limit_key LIKE ?", prefix + "%");
    }
}
