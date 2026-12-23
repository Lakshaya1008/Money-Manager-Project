package in.lakshayajain.moneymanager.repository;

import in.lakshayajain.moneymanager.entity.CategoryEntity;
import in.lakshayajain.moneymanager.entity.CategoryType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<CategoryEntity, Long> {

    //select * from tbl_categories where profile_id = ?1
    List<CategoryEntity> findByProfileId(Long profileId);

    //select * from tbl_categories where id = ?1 and profile_id = ?2
    Optional<CategoryEntity> findByIdAndProfileId(Long id, Long profileId);

    //select * from tbl_categories where type = ?1 and profile_id = ?2
    List<CategoryEntity> findByTypeAndProfileId(CategoryType type, Long profileId);

    boolean existsByNameIgnoreCaseAndTypeAndProfileId(String name, CategoryType type, Long profileId);
}
