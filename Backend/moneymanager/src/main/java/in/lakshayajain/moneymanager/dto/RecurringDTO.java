package in.lakshayajain.moneymanager.dto;

import in.lakshayajain.moneymanager.entity.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** One standing instruction. A request sends the whole of it; the next date is worked out here. */
@Builder
public record RecurringDTO(
        Long id,
        @NotBlank(message = "Name is required") @Size(max = 255, message = "Name can be at most 255 characters") String name,
        @NotNull(message = "Pick money in or money out") TransactionType type,
        @NotNull(message = "Amount is required") @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
        @Digits(integer = 12, fraction = 2, message = "Amount can have up to 12 digits and 2 decimal places")
        BigDecimal amount,
        @NotNull(message = "Please select a category") Long categoryId,
        String categoryName,
        @NotNull(message = "Pick an account") Long accountId,
        String accountName,
        @NotNull(message = "Pick a day of the month") @Min(value = 1, message = "The day is from 1 to 31")
        @Max(value = 31, message = "The day is from 1 to 31") Integer dayOfMonth,
        LocalDate nextDate,
        LocalDate endDate,
        Boolean paused,
        Boolean askAmount,
        String lastError,
        UUID requestKey) {
}
