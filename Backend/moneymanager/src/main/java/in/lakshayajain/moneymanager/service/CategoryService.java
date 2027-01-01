package in.lakshayajain.moneymanager.service;

import java.math.BigDecimal;
import in.lakshayajain.moneymanager.dto.CategoryDTO;
import in.lakshayajain.moneymanager.entity.CategoryEntity;
import in.lakshayajain.moneymanager.entity.CategoryType;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.exception.DuplicateResourceException;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {

    static final int MAX_CATEGORIES = 200;

    private final ProfileService profileService;
    private final CategoryRepository categoryRepository;

    @Transactional
    public CategoryDTO saveCategory(CategoryDTO categoryDTO) {
        ProfileEntity profile = profileService.getCurrentProfile();

        if (categoryDTO.getName() == null || categoryDTO.getName().trim().isEmpty())
            throw new ValidationException("name", "Category name is required");
        if (categoryDTO.getType() == null || categoryDTO.getType().trim().isEmpty())
            throw new ValidationException("type", "Category type is required. Valid types are: INCOME, EXPENSE");

        String type = categoryDTO.getType().toUpperCase();
        if (!type.equals("INCOME") && !type.equals("EXPENSE"))
            throw new ValidationException("type",
                    "Invalid category type '" + categoryDTO.getType() + "'. Valid types are: INCOME, EXPENSE");

        if (categoryRepository.findByProfileId(profile.getId()).size() >= MAX_CATEGORIES)
            throw new ValidationException("name", "You have reached the limit of " + MAX_CATEGORIES + " categories.");

        categoryDTO.setName(categoryDTO.getName().trim());
        if (categoryRepository.existsByNameIgnoreCaseAndTypeAndProfileId(
                categoryDTO.getName(), CategoryType.valueOf(type), profile.getId()))
            throw new DuplicateResourceException("Category", "name", categoryDTO.getName());

        CategoryEntity newCategory = toEntity(categoryDTO, profile);
        newCategory = categoryRepository.save(newCategory);
        return toDTO(newCategory);
    }

    @Transactional(readOnly = true)
    public List<CategoryDTO> getCategoriesForCurrentUser() {
        ProfileEntity profile = profileService.getCurrentProfile();
        List<CategoryEntity> categories = categoryRepository.findByProfileId(profile.getId());
        return categories.stream().map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryDTO> getCategoriesByTypeForCurrentUser(String type) {
        ProfileEntity profile = profileService.getCurrentProfile();

        if (type == null || type.trim().isEmpty())
            throw new ValidationException("type", "Category type parameter is required");

        String upperType = type.toUpperCase();
        if (!upperType.equals("INCOME") && !upperType.equals("EXPENSE"))
            throw new ValidationException("type",
                    "Invalid category type '" + type + "'. Valid types are: INCOME, EXPENSE");

        List<CategoryEntity> entities = categoryRepository.findByTypeAndProfileId(CategoryType.valueOf(upperType), profile.getId());
        return entities.stream().map(this::toDTO).toList();
    }

    @Transactional
    public CategoryDTO updateCategory(Long categoryId, CategoryDTO dto) {
        ProfileEntity profile = profileService.getCurrentProfile();
        CategoryEntity existing = categoryRepository.findByIdAndProfileId(categoryId, profile.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", categoryId));

        if (dto.getName() != null && dto.getName().trim().isEmpty())
            throw new ValidationException("name", "Category name cannot be empty");

        if (dto.getName() != null) dto.setName(dto.getName().trim());
        if (dto.getName() != null && !dto.getName().equalsIgnoreCase(existing.getName())) {
            if (categoryRepository.existsByNameIgnoreCaseAndTypeAndProfileId(dto.getName(), existing.getType(), profile.getId()))
                throw new DuplicateResourceException("Category", "name", dto.getName());
        }

        if (dto.getName() != null) existing.setName(dto.getName());
        if (dto.getIcon() != null) existing.setIcon(dto.getIcon());
        if (dto.getMonthlyLimit() != null) existing.setMonthlyLimit(limit(dto.getMonthlyLimit(), existing.getType()));

        existing = categoryRepository.save(existing);
        return toDTO(existing);
    }

    @Transactional
    public void deleteCategory(Long categoryId) {
        ProfileEntity profile = profileService.getCurrentProfile();
        CategoryEntity existing = categoryRepository.findByIdAndProfileId(categoryId, profile.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", categoryId));

        try {
            categoryRepository.delete(existing);
            // Run the DELETE now, inside this try, instead of when the transaction commits.
            categoryRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ValidationException("categoryId",
                    "Cannot delete category '" + existing.getName()
                            + "' because it has linked income or expense records, or a standing instruction uses it. "
                            + "Please change or delete those first.");
        }
    }

    // ─── Helper methods ───────────────────────────────────────────────────────

    private static BigDecimal limit(BigDecimal asked, CategoryType type) {
        return asked == null || asked.signum() == 0 || type != CategoryType.EXPENSE ? null : asked;
    }

    private CategoryEntity toEntity(CategoryDTO dto, ProfileEntity profile) {
        CategoryType type = CategoryType.valueOf(dto.getType().toUpperCase());
        return CategoryEntity.builder()
                .monthlyLimit(limit(dto.getMonthlyLimit(), type))
                .name(dto.getName())
                .icon(dto.getIcon())
                .profile(profile)
                .type(type)
                .build();
    }

    private CategoryDTO toDTO(CategoryEntity entity) {
        return CategoryDTO.builder()
                .id(entity.getId())
                .profileId(entity.getProfile() != null ? entity.getProfile().getId() : null)
                .name(entity.getName())
                .icon(entity.getIcon())
                .monthlyLimit(entity.getMonthlyLimit())
                .type(entity.getType() != null ? entity.getType().name() : null)
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}