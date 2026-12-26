package in.lakshayajain.moneymanager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** What a visitor may send to sign up. It has no id or other server-owned field. */
public record RegisterRequest(
        @NotBlank(message = "Full name is required") @Size(max = 255) String fullName,
        @NotBlank(message = "Email is required")
        @Pattern(regexp = "^\\s*+(?:[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\s*+)?$",
                message = "Invalid email format. Please provide a valid email address.")
        @Size(max = 255) String email,
        @NotBlank(message = "Password is required")
        @Size(min = 6, max = 72, message = "Password must be 6 to 72 characters long") String password,
        @Size(max = 255) String profileImageUrl) {
}
