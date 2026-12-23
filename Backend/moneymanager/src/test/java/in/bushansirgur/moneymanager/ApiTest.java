package in.bushansirgur.moneymanager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Starts the real application on a real PostgreSQL, so migrations and entity mappings are checked together. */
@SpringBootTest(properties = {"jwt.secret=test-secret-that-is-long-enough-for-hs256-signing", "spring.jpa.hibernate.ddl-auto=validate"})
class ApiTest {

    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    static {
        postgres.start();
    }

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void migrationsMatchTheEntitiesAndAddTheIndexes() {
        Integer indexes = jdbc.queryForObject("""
                SELECT count(*) FROM pg_indexes WHERE indexname IN ('idx_incomes_profile_date', 'idx_expenses_profile_date',
                'idx_incomes_category', 'idx_expenses_category', 'idx_categories_profile_type', 'uq_category_name')""",
                Integer.class);
        assertEquals(6, indexes);
    }
}
