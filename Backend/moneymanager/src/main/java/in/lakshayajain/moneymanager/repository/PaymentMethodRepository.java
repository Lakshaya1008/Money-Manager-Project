package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.PaymentMethodEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentMethodRepository extends JpaRepository<PaymentMethodEntity, Long> {

    List<PaymentMethodEntity> findByAccountProfileIdOrderById(Long profileId);

    Optional<PaymentMethodEntity> findByIdAndAccountProfileId(Long id, Long profileId);

    boolean existsByIdAndAccountId(Long id, Long accountId);

    long countByAccountId(Long accountId);

    Optional<PaymentMethodEntity> findByAccountIdAndRequestKey(Long accountId, UUID requestKey);
}
