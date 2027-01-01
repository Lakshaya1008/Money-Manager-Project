package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.AccountEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<AccountEntity, Long> {

    List<AccountEntity> findByProfileIdOrderById(Long profileId);

    Optional<AccountEntity> findByIdAndProfileId(Long id, Long profileId);

    Optional<AccountEntity> findByProfileIdAndIsDefaultTrue(Long profileId);

    boolean existsByProfileId(Long profileId);

    /** Lowest id first, so that two transfers at once cannot wait for each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AccountEntity a where a.profile.id = :me and a.id in :ids order by a.id")
    List<AccountEntity> lock(Long me, List<Long> ids);

    /** One row per account that has entries: its id and their sum. */
    @Query("select e.account.id, sum(e.amount) from EntryEntity e where e.account.profile.id = :me group by e.account.id")
    List<Object[]> entrySums(Long me);

    @Query("select coalesce(sum(e.amount), 0) from EntryEntity e where e.account.id = :account")
    BigDecimal entrySum(Long account);
}
