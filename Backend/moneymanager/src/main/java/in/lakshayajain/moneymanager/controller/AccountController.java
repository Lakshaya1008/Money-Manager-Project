package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.AccountDTO;
import in.lakshayajain.moneymanager.dto.PaymentMethodDTO;
import in.lakshayajain.moneymanager.service.AccountService;
import in.lakshayajain.moneymanager.service.ProfileService;
import in.lakshayajain.moneymanager.util.Once;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accounts;
    private final ProfileService profiles;

    @GetMapping("/accounts")
    public List<AccountDTO> list() {
        return accounts.list(profiles.getCurrentProfile().getId());
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDTO add(@Valid @RequestBody AccountDTO dto) {
        var me = profiles.getCurrentProfile();
        return Once.save(dto.requestKey(), () -> accounts.add(dto, me));
    }

    @PutMapping("/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable Long id, @Valid @RequestBody AccountDTO dto) {
        accounts.update(id, dto, profiles.getCurrentProfile());
    }

    @DeleteMapping("/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@PathVariable Long id) {
        accounts.close(id, profiles.getCurrentProfile());
    }

    @PostMapping("/accounts/{id}/default")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void makeDefault(@PathVariable Long id) {
        accounts.makeDefault(id, profiles.getCurrentProfile());
    }

    @PostMapping("/accounts/{id}/payment-methods")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentMethodDTO addPaymentMethod(@PathVariable Long id, @Valid @RequestBody PaymentMethodDTO dto) {
        var me = profiles.getCurrentProfile();
        return Once.save(dto.requestKey(), () -> accounts.addPaymentMethod(id, dto, me));
    }

    @DeleteMapping("/payment-methods/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removePaymentMethod(@PathVariable Long id) {
        accounts.removePaymentMethod(id, profiles.getCurrentProfile());
    }
}
