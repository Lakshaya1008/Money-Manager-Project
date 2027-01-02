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
    void plainDatesAndLowercaseCategoryTypesAreBroughtUpToDate() throws Exception {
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

                Flyway.configure().dataSource(db.getJdbcUrl(), db.getUsername(), db.getPassword())
                        .baselineOnMigrate(true).baselineVersion("1").load().migrate();

                // an account that never signed in is asked about emails; the rest keep what they had
                assertEquals("old@example.com:false,false,false active@example.com:true,true,true", one(sql,
                        "SELECT string_agg(email || ':' || emails_enabled || ',' || reports_enabled || ',' || emails_asked, "
                                + "' ' ORDER BY id) FROM profile"));
                assertEquals("INCOME,EXPENSE,INCOME", one(sql,
                        "SELECT string_agg(type, ',' ORDER BY id) FROM tbl_categories"));
                assertEquals("2025-10-01 00:00:00", one(sql, "SELECT date::text FROM tbl_incomes"));
                assertEquals("timestamp without time zone", one(sql, "SELECT data_type FROM information_schema.columns "
                        + "WHERE table_name = 'tbl_expenses' AND column_name = 'date'"));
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
