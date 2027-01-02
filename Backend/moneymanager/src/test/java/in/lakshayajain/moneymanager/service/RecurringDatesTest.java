package in.lakshayajain.moneymanager.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecurringDatesTest {

    @Test
    void theThirtyFirstUsesTheLastDayOfAShortMonthAndThenComesBack() {
        LocalDate february = RecurringService.next(LocalDate.of(2027, 1, 31), 31);

        assertEquals(LocalDate.of(2027, 2, 28), february);
        assertEquals(LocalDate.of(2027, 3, 31), RecurringService.next(february, 31));
        assertEquals(LocalDate.of(2028, 2, 29), RecurringService.next(LocalDate.of(2028, 1, 31), 30));
        assertEquals(LocalDate.of(2028, 1, 5), RecurringService.next(LocalDate.of(2027, 12, 5), 5));
    }

    @Test
    void theFirstDateIsThisMonthsIfItHasNotPassed() {
        assertEquals(LocalDate.of(2027, 4, 30), RecurringService.firstFrom(LocalDate.of(2027, 4, 30), 31));
        assertEquals(LocalDate.of(2027, 5, 1), RecurringService.firstFrom(LocalDate.of(2027, 4, 2), 1));
    }
}
