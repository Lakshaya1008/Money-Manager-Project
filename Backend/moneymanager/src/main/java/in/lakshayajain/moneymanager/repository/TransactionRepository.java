package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.TransactionEntity;
import in.lakshayajain.moneymanager.entity.TransactionType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<TransactionEntity, Long> {

    /** For a change: holds the entry, so that two changes at once happen one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TransactionEntity> findByIdAndProfileId(Long id, Long profileId);

    Optional<TransactionEntity> findByProfileIdAndRequestKey(Long profileId, UUID requestKey);

    boolean existsByProfileIdAndReferenceNo(Long profileId, String referenceNo);

    List<TransactionEntity> findByProfileIdAndReferenceNoAndType(Long profileId, String referenceNo, TransactionType type);

    long countByProfileIdAndType(Long profileId, TransactionType type);

    @Query("""
            select t from TransactionEntity t left join fetch t.category
            where t.profile.id = :me and t.type in :types
              and (:account = 0 or exists (select 1 from EntryEntity e where e.transaction = t and e.account.id = :account))
              and t.date between :start and :end
              and lower(t.name) like lower(concat('%', :keyword, '%'))""")
    List<TransactionEntity> search(Long me, Collection<TransactionType> types, long account,
                                   LocalDateTime start, LocalDateTime end, String keyword, Pageable page);

    @Query("select t from TransactionEntity t left join fetch t.category "
            + "where t.profile.id in :profileIds and t.date between :start and :end order by t.date")
    List<TransactionEntity> findForProfiles(List<Long> profileIds, LocalDateTime start, LocalDateTime end);
}
