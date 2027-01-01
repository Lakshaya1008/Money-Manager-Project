package in.lakshayajain.moneymanager;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Upgrades a database shaped like the early versions of the app left it. */
class OldDataUpgradeTest {

    @Test
    void anEarlyDatabaseIsBroughtUpToDateWithEveryRupee() throws Exception {
        try (PostgreSQLContainer db = new PostgreSQLContainer("postgres:16")) {
            db.start();
            try (Connection connection = db.createConnection(""); Statement sql = connection.createStatement()) {
                String schema = new String(getClass().getResourceAsStream("/db/migration/V1__schema.sql")
                        .readAllBytes(), StandardCharsets.UTF_8)
                        .replace("date TIMESTAMP(6),", "date DATE,");
                sql.execute(schema);
                sql.execute("INSERT INTO profile (email) VALUES ('old@example.com')");
                sql.execute("INSERT INTO profile (email, is_active) VALUES ('active@example.com', TRUE)");
                sql.execute("INSERT INTO tbl_categories (name, type, profile_id) VALUES "
                        + "('Pay', 'income', 1), ('Food', ' Expense ', 1), ('Odd', NULL, 1)");
                sql.execute("INSERT INTO tbl_incomes (name, amount, date, category_id, profile_id) "
                        + "VALUES ('Gift', 5, DATE '2025-10-01', 3, 1)");
                // another user, with an expense, a negative row from before amounts were checked, and an empty one
                sql.execute("INSERT INTO profile (email) VALUES ('two@example.com')");
                sql.execute("INSERT INTO tbl_categories (name, type, profile_id) VALUES ('Rent', 'EXPENSE', 3)");
                sql.execute("INSERT INTO tbl_expenses (name, amount, date, category_id, profile_id) VALUES "
                        + "('Flat', 900.10, DATE '2025-11-01', 4, 3), ('Correction', -100, DATE '2025-11-02', 4, 3), "
                        + "(NULL, NULL, NULL, 4, 3)");

                Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                        .baselineOnMigrate(true).baselineVersion("1").load().migrate();

                // an account that never signed in is asked about emails; the rest keep what they had
                assertEquals("old@example.com:false,false,false active@example.com:true,true,true "
                                + "two@example.com:false,false,false", one(sql,
                        "SELECT string_agg(email || ':' || emails_enabled || ',' || reports_enabled || ',' || emails_asked, "
                                + "' ' ORDER BY id) FROM profile"));
                assertEquals("INCOME,EXPENSE,INCOME,EXPENSE", one(sql,
                        "SELECT string_agg(type, ',' ORDER BY id) FROM tbl_categories"));
                assertEquals("2025-10-01 00:00:00", one(sql, "SELECT date::text FROM transactions WHERE type = 'INCOME'"));
                assertEquals("1:Cash:TRUE,2:Cash:TRUE,3:Cash:TRUE", one(sql, "SELECT string_agg(profile_id || ':' || name || ':' "
                        + "|| upper(is_default::text), ',' ORDER BY profile_id) FROM accounts"));
                // every old row that moved money is one entry, and each user's money adds up the same
                assertEquals("1:INCOME:5.00,3:EXPENSE:-800.10", one(sql, "SELECT string_agg(profile_id || ':' || type || ':' "
                        + "|| total, ',' ORDER BY profile_id, type) FROM (SELECT t.profile_id, t.type, sum(e.amount) AS total "
                        + "FROM transactions t JOIN account_entries e ON e.transaction_id = t.id "
                        + "GROUP BY t.profile_id, t.type) s"));
                assertEquals("3", one(sql, "SELECT count(*) FROM transactions"));
                assertEquals("3", one(sql, "SELECT count(*) FROM old_expenses"));
            }
        }
    }

    private static String one(Statement sql, String query) throws Exception {
        try (ResultSet result = sql.executeQuery(query)) {
            result.next();
            return result.getString(1);
        }
    }
}
