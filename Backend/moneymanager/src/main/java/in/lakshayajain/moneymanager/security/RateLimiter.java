package in.lakshayajain.moneymanager.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts attempts per key in 15 minute, one hour or one day windows. Kept in memory: it is per server instance and
 * starts again after a restart, which is enough while the app runs as one instance.
 */
@Component
public class RateLimiter {

    private static final long WINDOW_MILLIS = Duration.ofMinutes(15).toMillis();

    private record Window(long start, long length, int count) {
        boolean over(long now) {
            return now - start >= length;
        }
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    /** Records one attempt and says whether it is still within the limit. */
    public boolean tryAcquire(String key, int limit) {
        return tryAcquire(key, limit, WINDOW_MILLIS);
    }

    public boolean tryAcquireHourly(String key, int limit) {
        return tryAcquire(key, limit, Duration.ofHours(1).toMillis());
    }

    /** A daily allowance. A restart forgets it, like every count here. */
    public boolean tryAcquireDaily(String key, int limit) {
        return tryAcquire(key, limit, Duration.ofDays(1).toMillis());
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
    }
}
