package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.ProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface ProfileRepository extends JpaRepository<ProfileEntity, Long> {

    /** One statement, so a change made meanwhile cannot fail it; the new version stops an older copy turning them back on. */
    @Modifying
    @Transactional
    @Query("update ProfileEntity p set p.remindersEnabled = false, p.reportsEnabled = false, p.emailsAsked = true, p.version = p.version + 1, p.updatedAt = local datetime where p.id = :id")
    int turnEmailsOff(@Param("id") Long id);
    Optional<ProfileEntity> findByEmail(String email);
    Optional<ProfileEntity> findByActivationToken(String activationToken);
    Optional<ProfileEntity> findByResetPasswordToken(String resetPasswordToken);

    List<ProfileEntity> findByIsActiveTrue();
}