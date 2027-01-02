package in.lakshayajain.moneymanager.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** What is remembered about a shop: the category it was filed under, and whether it is a subscription. */
@Component
@RequiredArgsConstructor
public class MerchantRules {

    private final JdbcTemplate jdbc;

    public static String key(String merchant) {
        String name = merchant.trim().toUpperCase(Locale.ROOT);
        return name.length() > 100 ? name.substring(0, 100) : name;
    }

    public void remember(Long profileId, String merchant, Long categoryId) {
        jdbc.update("""
                INSERT INTO merchant_rules (profile_id, merchant, category_id) VALUES (?, ?, ?)
                ON CONFLICT (profile_id, merchant) DO UPDATE SET category_id = excluded.category_id""",
                profileId, key(merchant), categoryId);
    }

    /** Null if the shop has not been filed yet. */
    public Long categoryOf(Long profileId, String merchant) {
        List<Long> found = jdbc.queryForList(
                "SELECT category_id FROM merchant_rules WHERE profile_id = ? AND merchant = ? AND category_id IS NOT NULL",
                Long.class, profileId, key(merchant));
        return found.isEmpty() ? null : found.getFirst();
    }

    /** The category of the longest remembered shop named somewhere in a statement's line; null if none. */
    public Long categoryIn(Long profileId, String description) {
        List<Long> found = jdbc.queryForList(
                "SELECT category_id FROM merchant_rules WHERE profile_id = ? AND category_id IS NOT NULL"
                        + " AND length(merchant) >= 3 AND position(merchant in ?) > 0 ORDER BY length(merchant) DESC LIMIT 1",
                Long.class, profileId, description.toUpperCase(Locale.ROOT));
        return found.isEmpty() ? null : found.getFirst();
    }

    public void notASubscription(Long profileId, String merchant) {
        jdbc.update("""
                INSERT INTO merchant_rules (profile_id, merchant, not_subscription) VALUES (?, ?, TRUE)
                ON CONFLICT (profile_id, merchant) DO UPDATE SET not_subscription = TRUE""",
                profileId, key(merchant));
    }

    public Set<String> notSubscriptions(Long profileId) {
        return new HashSet<>(jdbc.queryForList(
                "SELECT merchant FROM merchant_rules WHERE profile_id = ? AND not_subscription", String.class, profileId));
    }
}
