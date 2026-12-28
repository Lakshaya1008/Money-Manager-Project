package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.dto.CategoryTotal;
import in.lakshayajain.moneymanager.entity.ExpenseEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface ExpenseRepository extends JpaRepository<ExpenseEntity, Long> {

    //select * from tbl_expenses where profile_id = ?1 order by date desc
    List<ExpenseEntity> findByProfileIdOrderByDateDesc(Long profileId);

    //select * from tbl_expenses where profile_id = ?1 order by date desc limit 5
    @Query("SELECT e FROM ExpenseEntity e LEFT JOIN FETCH e.category WHERE e.profile.id = :profileId ORDER BY e.date DESC LIMIT 5")
    List<ExpenseEntity> findTop5ByProfileIdOrderByDateDesc(@Param("profileId") Long profileId);

    @Query("SELECT SUM(e.amount) FROM ExpenseEntity e WHERE e.profile.id = :profileId")
    BigDecimal findTotalExpenseByProfileId(@Param("profileId") Long profileId);

    //select * from tbl_expenses where profile_id = ?1 and date between ?2 and ?3 and name like %?4%
    @Query("SELECT e FROM ExpenseEntity e LEFT JOIN FETCH e.category WHERE e.profile.id = :profileId AND e.date BETWEEN :startDate AND :endDate AND LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    List<ExpenseEntity> findByProfileIdAndDateBetweenAndNameContainingIgnoreCase(
            @Param("profileId") Long profileId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("keyword") String keyword,
            Pageable page
    );

    //select * from tbl_expenses where profile_id = ?1 and date between ?2 and ?3 with category fetch
    @Query("SELECT e FROM ExpenseEntity e LEFT JOIN FETCH e.category WHERE e.profile.id = :profileId AND e.date BETWEEN :startDate AND :endDate")
    List<ExpenseEntity> findByProfileIdAndDateBetween(@Param("profileId") Long profileId, @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    @Query("SELECT new in.lakshayajain.moneymanager.dto.CategoryTotal(e.category.name, SUM(e.amount)) FROM ExpenseEntity e "
            + "WHERE e.profile.id = :profileId GROUP BY e.category.id, e.category.name ORDER BY SUM(e.amount) DESC")
    List<CategoryTotal> totalsByCategory(@Param("profileId") Long profileId);

    @Query("SELECT e FROM ExpenseEntity e LEFT JOIN FETCH e.category WHERE e.profile.id IN :profileIds AND e.date BETWEEN :startDate AND :endDate ORDER BY e.date")
    List<ExpenseEntity> findForProfiles(@Param("profileIds") List<Long> profileIds, @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    long countByProfileId(Long profileId);
}
