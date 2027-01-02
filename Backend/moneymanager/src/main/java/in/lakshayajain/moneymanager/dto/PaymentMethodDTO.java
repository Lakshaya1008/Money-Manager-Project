package in.lakshayajain.moneymanager.dto;

import in.lakshayajain.moneymanager.entity.PaymentMethodType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record PaymentMethodDTO(
        Long id,
        @NotNull(message = "Pick debit card or UPI") PaymentMethodType type,
        @NotBlank(message = "Name is required") @Size(max = 100, message = "Name can be at most 100 characters")
        @Pattern(regexp = "(?!.*([0-9][ -]?){12}).*", message = "Do not type a card or account number here")
        String label,
        @Pattern(regexp = "[0-9]{4}|", message = "Enter only the last 4 digits") String last4,
        UUID requestKey) {
}
