package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.SafeToSpendDTO;
import in.lakshayajain.moneymanager.service.InsightsService;
import in.lakshayajain.moneymanager.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/insights")
public class InsightsController {

    private final InsightsService insights;
    private final ProfileService profiles;

    @GetMapping("/safe-to-spend")
    public SafeToSpendDTO safeToSpend() {
        return insights.safeToSpend(profiles.getCurrentProfile());
    }
}
