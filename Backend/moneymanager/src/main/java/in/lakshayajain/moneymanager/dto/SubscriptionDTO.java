package in.lakshayajain.moneymanager.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A payment that has come round each month. Only a suggestion until the person tracks it. */
public record SubscriptionDTO(String name, BigDecimal monthly, BigDecimal yearly, LocalDate next,
                              Long categoryId, Long accountId) {
}
