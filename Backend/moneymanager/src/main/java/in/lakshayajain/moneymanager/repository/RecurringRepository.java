package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.RecurringEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecurringRepository extends JpaRepository<RecurringEntity, Long> {

    @Query("select r from RecurringEntity r join fetch r.category join fetch r.account "
            + "where r.profile.id = :me order by r.nextDate, r.id")
    List<RecurringEntity> findMine(Long me);

    /** Holds the row, so that a run and a press cannot both add the same month. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RecurringEntity r where r.id = :id")
    Optional<RecurringEntity> lock(Long id);

    /** Money going out that someone wants mail about; 0 for everyone. */
    @Query("select r from RecurringEntity r join fetch r.category join fetch r.profile p where (:me = 0 or p.id = :me) "
            + "and r.type = in.lakshayajain.moneymanager.entity.TransactionType.EXPENSE and not r.isPaused "
            + "and p.isActive = true and p.remindersEnabled = true order by r.id")
    List<RecurringEntity> findBills(long me);

    @Modifying
    @Query("update RecurringEntity r set r.remindedFor = :due where r.id = :id")
    void markReminded(Long id, LocalDate due);

    Optional<RecurringEntity> findByProfileIdAndRequestKey(Long profileId, UUID requestKey);

    long countByProfileId(Long profileId);

    boolean existsByAccountId(Long accountId);

    @Query("select r.id from RecurringEntity r where r.nextDate <= :today and not r.isPaused and not r.askAmount "
            + "and (r.endDate is null or r.nextDate <= r.endDate)")
    List<Long> dueIds(LocalDate today);
}
