package in.lakshayajain.moneymanager.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The requests and replies of a statement import. An amount below 0 is money out. */
public interface ImportDTO {

    /** {@code columns}: which columns the person picked, kept for the account's next statement. */
    record Start(@NotNull Long accountId,
                 @NotNull @Pattern(regexp = "[0-9a-f]{64}", message = "The file could not be identified") String fileHash,
                 @Size(max = 100) String columns) {
    }

    /** {@code line} is the row's place in the file, so that rows sent twice are kept once. */
    record Row(@Min(0) @Max(4999) int line,
               @NotNull LocalDate date,
               @NotNull @Digits(integer = 12, fraction = 2, message = "An amount can have up to 12 digits and 2 decimal places")
               BigDecimal amount,
               @Size(max = 255) String description,
               @Pattern(regexp = "[A-Za-z0-9]{0,40}", message = "A reference number has only letters and digits, 40 at most")
               String referenceNo) {
    }

    record Rows(@NotEmpty @Size(max = 100, message = "Send at most 100 rows at a time") List<@Valid @NotNull Row> rows) {
    }

    enum Status {NEW, MATCHED, UNCLEAR}

    record Found(Long id, LocalDate date, BigDecimal amount, String description, Status status, Long categoryId) {
    }

    record Pick(@NotNull Long id, Long categoryId) {
    }

    record Confirm(@NotEmpty(message = "Pick at least one row") List<@Valid @NotNull Pick> rows) {
    }
}
