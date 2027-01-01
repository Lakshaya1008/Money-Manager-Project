package in.lakshayajain.moneymanager.dto;

import in.lakshayajain.moneymanager.entity.AccountType;
import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record AccountDTO(Long id, String name, AccountType type, String last4, BigDecimal openingBalance,
                         BigDecimal balance, BigDecimal creditLimit, boolean isDefault, boolean archived,
                         boolean inSafeToSpend) {
}
