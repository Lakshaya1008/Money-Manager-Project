package in.lakshayajain.moneymanager.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** What is still to pay of a card's last statement. */
public record CardBillDTO(LocalDate statementDate, LocalDate dueDate, BigDecimal unpaid, BigDecimal minimumDue) {
}
