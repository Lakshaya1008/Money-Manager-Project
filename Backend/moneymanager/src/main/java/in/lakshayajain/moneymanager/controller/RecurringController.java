package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.RecurringDTO;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.service.ProfileService;
import in.lakshayajain.moneymanager.service.RecurringService;
import in.lakshayajain.moneymanager.util.Once;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/recurring")
public class RecurringController {

    private final RecurringService recurring;
    private final ProfileService profiles;

    public record Month(@NotNull(message = "The due date is required") LocalDate dueDate,
                        @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
                        @Digits(integer = 12, fraction = 2, message = "Amount can have up to 12 digits and 2 decimal places")
                        BigDecimal amount) {
    }

    @GetMapping
    public List<RecurringDTO> list() {
        return recurring.list(profiles.getCurrentProfile());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecurringDTO add(@Valid @RequestBody RecurringDTO dto) {
        var me = profiles.getCurrentProfile();
        return Once.save(dto.requestKey(), () -> recurring.add(dto, me));
    }

    @PutMapping("/{id}")
    public RecurringDTO update(@PathVariable Long id, @Valid @RequestBody RecurringDTO dto) {
        return recurring.update(id, dto, profiles.getCurrentProfile());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        recurring.delete(id, profiles.getCurrentProfile());
    }

    @PostMapping("/{id}/pause")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pause(@PathVariable Long id) {
        recurring.pause(id, true, profiles.getCurrentProfile());
    }

    @PostMapping("/{id}/resume")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resume(@PathVariable Long id) {
        recurring.pause(id, false, profiles.getCurrentProfile());
    }

    @PostMapping("/{id}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@PathVariable Long id, @Valid @RequestBody Month month) {
        if (month.amount() == null) {
            throw new ValidationException("amount", "Amount is required");
        }
        recurring.settle(id, month.dueDate(), month.amount(), profiles.getCurrentProfile());
    }

    @PostMapping("/{id}/skip")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void skip(@PathVariable Long id, @Valid @RequestBody Month month) {
        recurring.settle(id, month.dueDate(), null, profiles.getCurrentProfile());
    }
}
