package in.lakshayajain.moneymanager.dto;

import in.lakshayajain.moneymanager.config.FlexibleLocalDateTimeDeserializer;
import in.lakshayajain.moneymanager.entity.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** One entry, as a request and as a reply. A request leaves out what it does not change. */
@Builder
public record TransactionDTO(
        Long id,
        TransactionType type,
        @Size(max = 255, message = "Name can be at most 255 characters") String name,
        @Size(max = 255) String icon,
        Long categoryId,
        String categoryName,
        @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
        @Digits(integer = 12, fraction = 2, message = "Amount can have up to 12 digits and 2 decimal places")
        BigDecimal amount,
        @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class) LocalDateTime date,
        Long accountId,
        Long toAccountId,
        Long paymentMethodId, // 0 in a request takes it off
        Long recurringId, // set by the server only
        LocalDate dueDate, // set by the server only; stays when the instruction is deleted
        UUID requestKey,
        // set once, from a pasted message or a statement line: the same one cannot be saved twice
        @Pattern(regexp = "[A-Za-z0-9]{0,40}", message = "A reference number has only letters and digits, 40 at most")
        String referenceNo,
        @Size(max = 255) String merchant, // in a request: the shop, so its category is remembered
        LocalDateTime createdAt) {
}
