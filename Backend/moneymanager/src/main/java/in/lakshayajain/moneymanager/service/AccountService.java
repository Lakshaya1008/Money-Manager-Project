package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.AccountDTO;
import in.lakshayajain.moneymanager.entity.AccountEntity;
import in.lakshayajain.moneymanager.entity.AccountType;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accounts;

    /** The one access check: an account that is this user's and not closed. */
    public AccountEntity open(Long id, ProfileEntity me) {
        return accounts.findByIdAndProfileId(id, me.getId())
                .filter(a -> !a.isArchived())
                .orElseThrow(() -> new ResourceNotFoundException("Account", id));
    }

    public AccountEntity defaultFor(ProfileEntity me) {
        // missing only for an account activated by the old server after the upgrade had run
        return accounts.findByProfileIdAndIsDefaultTrue(me.getId()).orElseGet(() -> accounts.save(cash(me)));
    }

    /** Holds both rows until the transfer is saved. */
    public void lock(ProfileEntity me, AccountEntity from, AccountEntity to) {
        accounts.lock(me.getId(), List.of(from.getId(), to.getId()));
    }

    /** Every account makes sense only with cash to start from. */
    public void createFirst(ProfileEntity profile) {
        if (!accounts.existsByProfileId(profile.getId())) {
            accounts.save(cash(profile));
        }
    }

    private static AccountEntity cash(ProfileEntity profile) {
        return AccountEntity.builder().profile(profile).name("Cash").type(AccountType.CASH).isDefault(true).build();
    }

    @Transactional(readOnly = true)
    public List<AccountDTO> list(Long profileId) {
        Map<Long, BigDecimal> sums = accounts.entrySums(profileId).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (BigDecimal) row[1]));
        return accounts.findByProfileIdOrderById(profileId).stream()
                .map(a -> AccountDTO.builder().id(a.getId()).name(a.getName()).type(a.getType()).last4(a.getLast4())
                        .openingBalance(a.getOpeningBalance())
                        .balance(a.getOpeningBalance().add(sums.getOrDefault(a.getId(), BigDecimal.ZERO)))
                        .creditLimit(a.getCreditLimit()).isDefault(a.isDefault()).archived(a.isArchived())
                        .inSafeToSpend(a.isInSafeToSpend()).build())
                .toList();
    }
}
