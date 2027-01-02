package in.lakshayajain.moneymanager.dto;

import in.lakshayajain.moneymanager.entity.AccountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * One account, as a reply and as a request. A request leaves out what it does not change; an empty
 * last4 or a credit limit of 0 clears it. {@code balance} is today's, negative for money owed on a card or to a
 * person.
 */
@Builder
public record AccountDTO(
        Long id,
        @Size(max = 100, message = "Name can be at most 100 characters")
        @Pattern(regexp = "(?!.*([0-9][ -]?){12}).*", message = "Do not type a card or account number here")
        String name,
        AccountType type,
        @Pattern(regexp = "[0-9]{4}|", message = "Enter only the last 4 digits") String last4,
        BigDecimal openingBalance,
        @Digits(integer = 12, fraction = 2, message = "Balance can have up to 12 digits and 2 decimal places")
        BigDecimal balance,
        @DecimalMin(value = "0", message = "Credit limit cannot be negative")
        @Digits(integer = 12, fraction = 2, message = "Credit limit can have up to 12 digits and 2 decimal places")
        BigDecimal creditLimit,
        Boolean isDefault,
        Boolean archived,
        Boolean inSafeToSpend,
        // cards only; 0 takes each off
        @Min(value = 0, message = "Statement day is a day from 1 to 31") @Max(value = 31, message = "Statement day is a day from 1 to 31")
        Integer statementDay,
        @Min(value = 0, message = "Due day is a day from 1 to 31") @Max(value = 31, message = "Due day is a day from 1 to 31")
        Integer dueDay,
        @DecimalMin(value = "0", message = "Minimum due cannot be negative")
        @Digits(integer = 12, fraction = 2, message = "Minimum due can have up to 12 digits and 2 decimal places")
        BigDecimal minimumDue,
        // people only: when it is to be paid back; empty takes it off
        @Pattern(regexp = "20[0-9]{2}-[0-9]{2}-[0-9]{2}|", message = "Enter a date as 2027-01-31")
        String dueDate,
        CardBillDTO bill, // worked out by the server
        String importColumns, // set when a statement is imported
        List<PaymentMethodDTO> paymentMethods,
        UUID requestKey) { // in a request: sent twice, it adds once
}
