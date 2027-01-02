package in.lakshayajain.moneymanager.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StatementDayTest {

    // every day of two years, one of them a leap year, against walking back a day at a time
    @Test
    void theLastStatementIsTheLatestStatementDayThatHasEnded() {
        for (int day = 1; day <= 31; day++) {
            for (LocalDate today = LocalDate.of(2027, 1, 1); today.getYear() < 2029; today = today.plusDays(1)) {
                LocalDate expected = today.minusDays(1);
                while (expected.getDayOfMonth() != Math.min(day, YearMonth.from(expected).lengthOfMonth())) {
                    expected = expected.minusDays(1);
                }
                assertEquals(expected, AccountService.lastStatement(today, day), today + ", day " + day);
            }
        }
    }
}
