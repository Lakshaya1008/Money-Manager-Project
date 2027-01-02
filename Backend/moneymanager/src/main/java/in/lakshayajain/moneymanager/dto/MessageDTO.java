package in.lakshayajain.moneymanager.dto;

import in.lakshayajain.moneymanager.entity.TransactionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** An entry read from a pasted message, for the person to check. Nothing of it is saved. */
public record MessageDTO(TransactionType type, BigDecimal amount, String merchant, LocalDate date, String referenceNo,
                         Long accountId, Long paymentMethodId, Long categoryId, boolean alreadySaved) {

    public record Pasted(@NotBlank(message = "Paste a message") @Size(max = 1000, message = "Paste one message at a time")
                         String text) {

        // keeps the message out of any log that prints the request
        @Override
        public String toString() {
            return "Pasted";
        }
    }
}
