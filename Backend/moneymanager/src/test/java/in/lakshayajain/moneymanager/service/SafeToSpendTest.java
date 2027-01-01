package in.lakshayajain.moneymanager.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SafeToSpendTest {

    private static BigDecimal rupees(long amount) {
        return BigDecimal.valueOf(amount);
    }

    // the design's example: 23 December, nine days to payday on the 1st
    @Test
    void whatIsLeftIsSharedOverTheDaysAndTodaysSpendingComesOffIt() {
        var morning = InsightsService.share(rupees(22_000), rupees(0), rupees(8_000), rupees(5_000), 9).build();
        var afterSpending = InsightsService.share(rupees(21_700), rupees(300), rupees(8_000), rupees(5_000), 9).build();

        assertEquals(rupees(1_000), morning.perDay());
        assertEquals(rupees(1_000), afterSpending.perDay());
        assertEquals(rupees(700), afterSpending.leftToday());
    }

    @Test
    void beingShortIsSaidAsSuchAndNeverAsANegativeDay() {
        var result = InsightsService.share(rupees(6_800), rupees(0), rupees(8_000), rupees(0), 9).build();

        assertEquals(rupees(0), result.perDay());
        assertEquals(rupees(1_200), result.shortBy());
    }

    @Test
    void spendingPastWhatIsLeftTodayIsShortAtOnce() {
        var result = InsightsService.share(rupees(-15_000), rupees(40_000), rupees(0), rupees(0), 10).build();

        assertEquals(rupees(15_000), result.shortBy());
        assertEquals(rupees(2_500), result.perDay());
    }
}
