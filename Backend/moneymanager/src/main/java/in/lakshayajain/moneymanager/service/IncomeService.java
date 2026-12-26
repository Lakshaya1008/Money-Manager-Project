package in.lakshayajain.moneymanager.service;

import java.util.Map;
import java.util.stream.Collectors;
import in.lakshayajain.moneymanager.util.DateRange;
import java.time.Clock;
import org.springframework.data.domain.Pageable;
import in.lakshayajain.moneymanager.dto.IncomeDTO;
import in.lakshayajain.moneymanager.entity.CategoryEntity;
import in.lakshayajain.moneymanager.entity.CategoryType;
import in.lakshayajain.moneymanager.entity.IncomeEntity;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.CategoryRepository;
import in.lakshayajain.moneymanager.repository.IncomeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class IncomeService {

    // Downloads and the daily report load a user's entries at once, on a small server.
    static final int MAX_ENTRIES = 10_000;

    private final CategoryRepository categoryRepository;
    private final IncomeRepository incomeRepository;
    private final ProfileService profileService;
    private final Clock clock;

    @Transactional
    public IncomeDTO addIncome(IncomeDTO dto) {
        ProfileEntity profile = profileService.getCurrentProfile();
        if (incomeRepository.countByProfileId(profile.getId()) >= MAX_ENTRIES)
            throw new ValidationException("income", "You have reached the limit of " + MAX_ENTRIES + " incomes. Delete some to add more.");

        if (dto.getName() == null || dto.getName().trim().isEmpty())
            throw new ValidationException("name", "Income name is required");
        if (dto.getAmount() == null || dto.getAmount().compareTo(BigDecimal.ZERO) <= 0)
            throw new ValidationException("amount", "Amount must be greater than zero");
        if (dto.getCategoryId() == null)
            throw new ValidationException("categoryId", "Category ID is required. Please select a category for this income.");

        if (dto.getDate() == null) dto.setDate(LocalDateTime.now(clock));

        CategoryEntity category = categoryRepository.findByIdAndProfileId(dto.getCategoryId(), profile.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category with ID " + dto.getCategoryId() + " not found."));

        if (category.getType() != CategoryType.INCOME)
            throw new ValidationException("categoryId",
                    "Category '" + category.getName() + "' is not an income category.");

        IncomeEntity newIncome = toEntity(dto, profile, category);
        newIncome = incomeRepository.save(newIncome);
        return toDTO(newIncome);
    }

    @Transactional
    public IncomeDTO updateIncome(Long incomeId, IncomeDTO dto) {
        ProfileEntity profile = profileService.getCurrentProfile();

        IncomeEntity existing = incomeRepository.findById(incomeId)
                .orElseThrow(() -> new ResourceNotFoundException("Income", incomeId));

        if (!existing.getProfile().getId().equals(profile.getId()))
            throw new ResourceNotFoundException("Income", incomeId);

        if (dto.getName() != null && dto.getName().trim().isEmpty())
            throw new ValidationException("name", "Income name cannot be empty");
        if (dto.getAmount() != null && dto.getAmount().compareTo(BigDecimal.ZERO) <= 0)
            throw new ValidationException("amount", "Amount must be greater than zero");

        if (dto.getName() != null) existing.setName(dto.getName().trim());
        if (dto.getAmount() != null) existing.setAmount(dto.getAmount());
        if (dto.getDate() != null) existing.setDate(dto.getDate());
        if (dto.getIcon() != null) existing.setIcon(dto.getIcon());

        if (dto.getCategoryId() != null) {
            CategoryEntity category = categoryRepository.findByIdAndProfileId(dto.getCategoryId(), profile.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Category with ID " + dto.getCategoryId() + " not found."));
            if (category.getType() != CategoryType.INCOME)
                throw new ValidationException("categoryId",
                        "Category '" + category.getName() + "' is not an income category.");
            existing.setCategory(category);
        }

        existing = incomeRepository.save(existing);
        return toDTO(existing);
    }

    @Transactional(readOnly = true)
    public List<IncomeDTO> getCurrentMonthIncomesForCurrentUser() {
        ProfileEntity profile = profileService.getCurrentProfile();
        DateRange month = DateRange.month(clock);
        return incomeRepository.findByProfileIdAndDateBetween(profile.getId(), month.start(), month.end())
                .stream().map(this::toDTO).toList();
    }

    @Transactional
    public void deleteIncome(Long incomeId) {
        ProfileEntity profile = profileService.getCurrentProfile();
        IncomeEntity entity = incomeRepository.findById(incomeId)
                .orElseThrow(() -> new ResourceNotFoundException("Income", incomeId));
        if (!entity.getProfile().getId().equals(profile.getId()))
            throw new ResourceNotFoundException("Income", incomeId);
        incomeRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public List<IncomeDTO> getLatest5IncomesForCurrentUser() {
        ProfileEntity profile = profileService.getCurrentProfile();
        return incomeRepository.findTop5ByProfileIdOrderByDateDesc(profile.getId())
                .stream().map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public BigDecimal getTotalIncomeForCurrentUser() {
        ProfileEntity profile = profileService.getCurrentProfile();
        BigDecimal total = incomeRepository.findTotalIncomeByProfileId(profile.getId());
        return total != null ? total : BigDecimal.ZERO;
    }

    @Transactional(readOnly = true)
    public List<IncomeDTO> filterIncomes(LocalDateTime startDate, LocalDateTime endDate, String keyword, Sort sort) {
        return filterIncomes(startDate, endDate, keyword, Pageable.unpaged(sort));
    }

    @Transactional(readOnly = true)
    public List<IncomeDTO> filterIncomes(LocalDateTime startDate, LocalDateTime endDate, String keyword, Pageable page) {
        ProfileEntity profile = profileService.getCurrentProfile();
        DateRange range = DateRange.of(startDate, endDate, clock);
        return incomeRepository.findByProfileIdAndDateBetweenAndNameContainingIgnoreCase(
                        profile.getId(), range.start(), range.end(), keyword != null ? keyword : "", page)
                .stream().map(this::toDTO).toList();
    }

    /** Entries of several users in one query, for the daily report. */
    @Transactional(readOnly = true)
    public Map<Long, List<IncomeDTO>> getIncomesByProfile(List<Long> profileIds, DateRange range) {
        return incomeRepository.findForProfiles(profileIds, range.start(), range.end()).stream()
                .collect(Collectors.groupingBy(entry -> entry.getProfile().getId(),
                        Collectors.mapping(this::toDTO, Collectors.toList())));
    }

    private IncomeEntity toEntity(IncomeDTO dto, ProfileEntity profile, CategoryEntity category) {
        return IncomeEntity.builder()
                .name(dto.getName().trim())
                .icon(dto.getIcon())
                .amount(dto.getAmount())
                .date(dto.getDate())
                .profile(profile)
                .category(category)
                .build();
    }

    private IncomeDTO toDTO(IncomeEntity entity) {
        return IncomeDTO.builder()
                .id(entity.getId())
                .name(entity.getName())
                .icon(entity.getIcon())
                .categoryId(entity.getCategory() != null ? entity.getCategory().getId() : null)
                .categoryName(entity.getCategory() != null ? entity.getCategory().getName() : "N/A")
                .amount(entity.getAmount())
                .date(entity.getDate())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}