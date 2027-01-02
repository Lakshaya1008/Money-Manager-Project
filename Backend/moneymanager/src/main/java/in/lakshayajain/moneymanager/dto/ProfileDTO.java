package in.lakshayajain.moneymanager.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ProfileDTO {

    private Long id;
    private String fullName;
    private String email;

    // WRITE_ONLY = accepted in incoming JSON (requests) but never included in outgoing JSON (responses).
    // @JsonIgnore was wrong here — it blocked deserialization too, so password always arrived as null
    // at the backend, causing "Password is required" even when the user had typed one.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    private String profileImageUrl;
    private Boolean remindersEnabled;
    private Boolean reportsEnabled;

    // The single switch a page opened before this release still sends: it means both.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Boolean emailsEnabled;
    private Boolean emailsAsked;

    // 0 takes the payday off
    @Min(value = 0, message = "Payday is a day from 1 to 31") @Max(value = 31, message = "Payday is a day from 1 to 31")
    private Integer payday;

    @DecimalMin(value = "0", message = "Savings cannot be negative")
    @Digits(integer = 12, fraction = 2, message = "Savings can have up to 12 digits and 2 decimal places")
    private BigDecimal monthlySavingsTarget;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}