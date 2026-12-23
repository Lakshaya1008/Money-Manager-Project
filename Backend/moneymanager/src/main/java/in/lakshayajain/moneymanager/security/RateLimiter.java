package in.lakshayajain.moneymanager.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts attempts per key in 15 minute windows. Kept in memory: it is per server instance and
 * starts again after a restart, which is enough while the app runs as one instance.
 */
@Component
public class RateLimiter {

    private static final long WINDOW_MILLIS = Duration.ofMinutes(15).toMillis();

    private record Window(long start, int count) {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    /** Records one attempt and says whether it is still within the limit. */
    public boolean tryAcquire(String key, int limit) {
        long now = System.currentTimeMillis();
        if (windows.size() > 10_000) {
            windows.values().removeIf(w -> now - w.start() >= WINDOW_MILLIS);
        }
        Window window = windows.merge(key, new Window(now, 1), (old, fresh) ->
                now - old.start() >= WINDOW_MILLIS ? fresh : new Window(old.start(), old.count() + 1));
        return window.count() <= limit;
    }

    public void reset(String key) {
        windows.remove(key);
    }
}
