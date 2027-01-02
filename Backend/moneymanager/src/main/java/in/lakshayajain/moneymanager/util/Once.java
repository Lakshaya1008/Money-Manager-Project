package in.lakshayajain.moneymanager.util;

import org.springframework.dao.DataIntegrityViolationException;

import java.util.UUID;
import java.util.function.Supplier;

/** For a save that carries a request key. */
public final class Once {

    private Once() {
    }

    /** The same save sent twice at once: the other one got there first, so asking again answers with it. */
    public static <T> T save(UUID requestKey, Supplier<T> save) {
        try {
            return save.get();
        } catch (DataIntegrityViolationException e) {
            if (requestKey == null) {
                throw e;
            }
            return save.get();
        }
    }
}
