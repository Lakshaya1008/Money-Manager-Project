package in.lakshayajain.moneymanager.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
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
public class CategoryDTO {

    private Long id;
    private Long profileId;
    @Size(max = 255, message = "Name can be at most 255 characters")
    private String name;
    private String icon;
    private String type;
    // 0 takes the limit off
    @DecimalMin(value = "0", message = "The limit cannot be negative")
    @Digits(integer = 12, fraction = 2, message = "The limit can have up to 12 digits and 2 decimal places")
    private BigDecimal monthlyLimit;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
