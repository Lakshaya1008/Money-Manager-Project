package in.lakshayajain.moneymanager.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** An estimate: today's money, and what it would be at the end of each coming day. */
public record CashFlowDTO(BigDecimal today, List<Day> days) {

    public record Day(LocalDate date, BigDecimal balance) {
    }
}
