package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.AccountEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<AccountEntity, Long> {

    List<AccountEntity> findByProfileIdOrderById(Long profileId);

    Optional<AccountEntity> findByIdAndProfileId(Long id, Long profileId);

    Optional<AccountEntity> findByProfileIdAndIsDefaultTrue(Long profileId);

    boolean existsByProfileId(Long profileId);

    long countByProfileId(Long profileId);

    Optional<AccountEntity> findByProfileIdAndRequestKey(Long profileId, UUID requestKey);

    /** Lowest id first, so that two transfers at once cannot wait for each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AccountEntity a where a.profile.id = :me and a.id in :ids order by a.id")
    List<AccountEntity> lock(Long me, List<Long> ids);

    /** One row per account that has entries: its id and their sum. */
    @Query("select e.account.id, sum(e.amount) from EntryEntity e where e.account.profile.id = :me group by e.account.id")
    List<Object[]> entrySums(Long me);
}
