package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.IncomeEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface IncomeRepository extends JpaRepository<IncomeEntity, Long> {

    //select * from tbl_incomes where profile_id = ?1 order by date desc
    List<IncomeEntity> findByProfileIdOrderByDateDesc(Long profileId);

    //select * from tbl_incomes where profile_id = ?1 order by date desc limit 5
    @Query("SELECT i FROM IncomeEntity i LEFT JOIN FETCH i.category WHERE i.profile.id = :profileId ORDER BY i.date DESC LIMIT 5")
    List<IncomeEntity> findTop5ByProfileIdOrderByDateDesc(@Param("profileId") Long profileId);

    @Query("SELECT SUM(i.amount) FROM IncomeEntity i WHERE i.profile.id = :profileId")
    BigDecimal findTotalIncomeByProfileId(@Param("profileId") Long profileId);

    //select * from tbl_incomes where profile_id = ?1 and date between ?2 and ?3 and name like %?4%
    @Query("SELECT i FROM IncomeEntity i LEFT JOIN FETCH i.category WHERE i.profile.id = :profileId AND i.date BETWEEN :startDate AND :endDate AND LOWER(i.name) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    List<IncomeEntity> findByProfileIdAndDateBetweenAndNameContainingIgnoreCase(
            @Param("profileId") Long profileId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("keyword") String keyword,
            Pageable page
    );

    //select * from tbl_incomes where profile_id = ?1 and date between ?2 and ?3 with category fetch
    @Query("SELECT i FROM IncomeEntity i LEFT JOIN FETCH i.category WHERE i.profile.id = :profileId AND i.date BETWEEN :startDate AND :endDate")
    List<IncomeEntity> findByProfileIdAndDateBetween(@Param("profileId") Long profileId, @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    @Query("SELECT e FROM IncomeEntity e LEFT JOIN FETCH e.category WHERE e.profile.id IN :profileIds AND e.date BETWEEN :startDate AND :endDate ORDER BY e.date")
    List<IncomeEntity> findForProfiles(@Param("profileIds") List<Long> profileIds, @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    long countByProfileId(Long profileId);
}
