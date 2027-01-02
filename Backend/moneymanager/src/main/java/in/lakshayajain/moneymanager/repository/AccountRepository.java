package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.AccountEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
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

    /** What one account's entries added up to by the statement, and what has come into it since. */
    @Query("select coalesce(sum(case when t.date <= :statement then e.amount else 0 end), 0),"
            + " coalesce(sum(case when t.date > :statement and e.amount > 0 then e.amount else 0 end), 0)"
            + " from EntryEntity e join e.transaction t where e.account.id = :account and t.date <= :now")
    List<Object[]> statementSums(Long account, LocalDateTime statement, LocalDateTime now);

    /** Open cards with their days set, of one user who wants reminders; 0 means everyone's. */
    @Query("select a from AccountEntity a join fetch a.profile p where a.statementDay is not null and a.dueDay is not null"
            + " and a.isArchived = false and p.isActive = true and p.remindersEnabled = true and (:me = 0 or p.id = :me)")
    List<AccountEntity> findBillingCards(long me);

    /** Open person accounts with a date to pay back by, of users who want reminders; 0 means everyone's. */
    @Query("select a from AccountEntity a join fetch a.profile p where a.type = in.lakshayajain.moneymanager.entity.AccountType.PERSON"
            + " and a.dueDate is not null and a.isArchived = false and p.isActive = true and p.remindersEnabled = true"
            + " and (:me = 0 or p.id = :me)")
    List<AccountEntity> findDuePeople(long me);

    @Query("select coalesce(sum(e.amount), 0) from EntryEntity e where e.account.id = :account")
    BigDecimal sum(Long account);

    @Modifying
    @Query("update AccountEntity a set a.remindedFor = :due where a.id = :id")
    void markReminded(Long id, LocalDate due);
}
