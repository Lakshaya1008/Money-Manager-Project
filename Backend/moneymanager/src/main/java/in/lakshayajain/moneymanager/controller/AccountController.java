package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.AccountDTO;
import in.lakshayajain.moneymanager.service.AccountService;
import in.lakshayajain.moneymanager.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/accounts")
public class AccountController {

    private final AccountService accounts;
    private final ProfileService profiles;

    @GetMapping
    public List<AccountDTO> list() {
        return accounts.list(profiles.getCurrentProfile().getId());
    }
}
