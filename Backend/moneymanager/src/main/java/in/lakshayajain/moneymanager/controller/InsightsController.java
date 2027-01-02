package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.CashFlowDTO;
import in.lakshayajain.moneymanager.dto.SafeToSpendDTO;
import in.lakshayajain.moneymanager.dto.SubscriptionDTO;
import in.lakshayajain.moneymanager.service.InsightsService;
import in.lakshayajain.moneymanager.service.MerchantRules;
import in.lakshayajain.moneymanager.service.ProfileService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/insights")
public class InsightsController {

    private final InsightsService insights;
    private final ProfileService profiles;
    private final MerchantRules rules;

    @GetMapping("/safe-to-spend")
    public SafeToSpendDTO safeToSpend() {
        return insights.safeToSpend(profiles.getCurrentProfile());
    }

    @GetMapping("/cash-flow")
    public CashFlowDTO cashFlow(@RequestParam(defaultValue = "30") int days) {
        return insights.cashFlow(profiles.getCurrentProfile(), days);
    }

    @GetMapping("/subscriptions")
    public List<SubscriptionDTO> subscriptions() {
        return insights.subscriptions(profiles.getCurrentProfile());
    }

    @PostMapping("/subscriptions/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@Valid @RequestBody Dismissed dismissed) {
        rules.notASubscription(profiles.getCurrentProfile().getId(), dismissed.name());
    }

    public record Dismissed(@NotBlank @Size(max = 255) String name) {
    }
}
