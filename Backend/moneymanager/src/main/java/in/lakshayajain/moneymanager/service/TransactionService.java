package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.AccountEntity;
import in.lakshayajain.moneymanager.entity.CategoryEntity;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.entity.RecurringEntity;
import in.lakshayajain.moneymanager.entity.TransactionEntity;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.CategoryRepository;
import in.lakshayajain.moneymanager.repository.TransactionRepository;
import in.lakshayajain.moneymanager.util.DateRange;
import in.lakshayajain.moneymanager.util.Reference;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TransactionService {

    // Downloads and the daily report load a user's entries at once, on a small server. Per type.
    static final int MAX_ENTRIES = 10_000;

    private final TransactionRepository transactions;
    private final CategoryRepository categories;
    private final AccountService accounts;
    private final ProfileService profiles;
    private final JdbcTemplate jdbc;
    private final MerchantRules rules;
    private final Clock clock;

    @Transactional
    public TransactionDTO add(TransactionDTO dto) {
        ProfileEntity me = profiles.getCurrentProfile();
        if (dto.requestKey() != null) { // a double tap, or a retry of a save that got through
            Optional<TransactionEntity> done = transactions.findByProfileIdAndRequestKey(me.getId(), dto.requestKey());
            if (done.isPresent()) {
                return toDTO(done.get());
            }
        }
        if (dto.type() == null) {
            throw new ValidationException("type", "Type is required: income, expense or transfer");
        }
        requireRoom(me, dto.type());
        TransactionEntity entry = new TransactionEntity();
        entry.setProfile(me);
        entry.setType(dto.type());
        entry.setRequestKey(dto.requestKey());
        entry.setDate(LocalDateTime.now(clock));
        apply(entry, dto, me);
        String reference = Reference.of(dto.referenceNo());
        if (reference != null) {
            List<TransactionEntity> same = transactions.findByProfileIdAndReferenceNoAndType(me.getId(), reference, dto.type());
            if (same.stream().anyMatch(t -> t.amount().compareTo(entry.amount()) == 0)) {
                throw new ValidationException("referenceNo", "This payment is already in your passbook");
            }
            if (same.isEmpty()) { // a fee under its payment's number is kept without it
                entry.setReferenceNo(reference);
            }
        }
        Runnable dates = accounts.keepingDates(me, entry.from().getId(), id(entry.to()));
        TransactionDTO saved = toDTO(transactions.save(entry));
        dates.run();
        // a shop is where money is spent: a refund from it must not change what it is filed under
        if (dto.merchant() != null && !dto.merchant().isBlank() && dto.type() == TransactionType.EXPENSE) {
            rules.remember(me.getId(), dto.merchant(), saved.categoryId());
        }
        return saved;
    }

    private void requireRoom(ProfileEntity me, TransactionType type) {
        if (transactions.countByProfileIdAndType(me.getId(), type) >= MAX_ENTRIES) {
            throw new ValidationException("type", "You have reached the limit of " + MAX_ENTRIES + " "
                    + type.name().toLowerCase() + " entries. Delete some to add more.");
        }
    }

    /** The entry a standing instruction adds for one due date. The database refuses a second one. */
    @Transactional
    public void addDue(RecurringEntity instruction, BigDecimal amount, LocalDate due) {
        requireRoom(instruction.getProfile(), instruction.getType());
        TransactionEntity entry = new TransactionEntity();
        entry.setProfile(instruction.getProfile());
        entry.setType(instruction.getType());
        entry.setName(instruction.getName());
        entry.setCategory(instruction.getCategory());
        entry.setIcon(instruction.getCategory().getIcon());
        entry.setDate(due.atStartOfDay());
        entry.setRecurringId(instruction.getId());
        entry.setDueDate(due);
        entry.post(instruction.getAccount(), null, amount);
        Runnable dates = accounts.keepingDates(instruction.getProfile(), instruction.getAccount().getId());
        transactions.save(entry);
        dates.run();
    }

    @Transactional(readOnly = true)
    public Optional<TransactionDTO> saved(UUID requestKey) {
        return transactions.findByProfileIdAndRequestKey(profiles.getCurrentProfile().getId(), requestKey)
                .map(this::toDTO);
    }

    @Transactional
    public TransactionDTO update(Long id, TransactionDTO dto) {
        ProfileEntity me = profiles.getCurrentProfile();
        TransactionEntity entry = mine(id, me);
        if (dto.type() != null && dto.type() != entry.getType()) {
            throw new ValidationException("type", "The type of an entry cannot be changed");
        }
        keepHistory(entry);
        Runnable dates = accounts.keepingDates(me, entry.from().getId(), id(entry.to()), dto.accountId(), dto.toAccountId());
        apply(entry, dto, me);
        TransactionDTO saved = toDTO(transactions.save(entry));
        dates.run();
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        ProfileEntity me = profiles.getCurrentProfile();
        TransactionEntity entry = mine(id, me);
        keepHistory(entry);
        Runnable dates = accounts.keepingDates(me, entry.from().getId(), id(entry.to()));
        transactions.delete(entry);
        dates.run();
    }

    /** The current user's entries. An account id of 0 means any account. */
    @Transactional(readOnly = true)
    public List<TransactionDTO> search(Collection<TransactionType> types, long accountId, DateRange range,
                                       String keyword, Pageable page) {
        return transactions.search(profiles.getCurrentProfile().getId(), types, accountId, range.start(), range.end(),
                keyword, page).stream().map(this::toDTO).toList();
    }

    /** Every entry that matches, newest first. */
    @Transactional(readOnly = true)
    public List<TransactionDTO> search(Collection<TransactionType> types, DateRange range, String keyword) {
        return search(types, 0, range, keyword);
    }

    /** As above, for one account; 0 means any. */
    @Transactional(readOnly = true)
    public List<TransactionDTO> search(Collection<TransactionType> types, long accountId, DateRange range, String keyword) {
        return search(types, accountId, range, keyword, Pageable.unpaged(sort("date", "desc")));
    }

    @Transactional(readOnly = true)
    public List<TransactionDTO> thisMonth(TransactionType type) {
        return search(EnumSet.of(type), DateRange.month(clock), "");
    }

    /** Entries of several users in one query, oldest first, for the daily report. */
    @Transactional(readOnly = true)
    public Map<Long, List<TransactionDTO>> byProfiles(List<Long> profileIds, DateRange range) {
        return transactions.findForProfiles(profileIds, range.start(), range.end()).stream()
                .collect(Collectors.groupingBy(entry -> entry.getProfile().getId(),
                        Collectors.mapping(this::toDTO, Collectors.toList())));
    }

    /** One page, sorted as asked. Sorting by id too keeps pages stable when two rows have the same value. */
    public static Pageable page(int page, int size, String sortField, String sortOrder) {
        return PageRequest.of(page, size, sort(sortField, sortOrder));
    }

    public static Sort sort(String field, String order) {
        String column = switch (field) {
            case "date", "name" -> field;
            case "amount" -> "shownAmount";
            default -> throw new ValidationException("sortField",
                    "Invalid sort field '" + field + "'. Valid values are: 'date', 'amount', 'name'");
        };
        Sort.Direction direction = "asc".equalsIgnoreCase(order) ? Sort.Direction.ASC : Sort.Direction.DESC;
        return Sort.by(direction, column, "id");
    }

    private static Long id(AccountEntity account) {
        return account == null ? null : account.getId();
    }

    private TransactionEntity mine(Long id, ProfileEntity me) {
        return transactions.findByIdAndProfileId(id, me.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Entry", id));
    }

    private void apply(TransactionEntity entry, TransactionDTO dto, ProfileEntity me) {
        boolean isNew = entry.getEntries().isEmpty();
        if (dto.name() != null || isNew) {
            if (dto.name() == null || dto.name().isBlank()) {
                throw new ValidationException("name", "Name is required");
            }
            entry.setName(dto.name().trim());
        }
        if (dto.icon() != null) {
            entry.setIcon(dto.icon());
        }
        if (dto.date() != null) {
            entry.setDate(dto.date());
        }
        if (entry.getType() != TransactionType.TRANSFER) {
            if (dto.categoryId() != null) {
                entry.setCategory(category(dto.categoryId(), me, entry.getType()));
            } else if (isNew) {
                throw new ValidationException("categoryId", "Please select a category for this entry");
            }
        }
        BigDecimal amount = dto.amount() != null ? dto.amount() : isNew ? null : entry.amount();
        if (amount == null || (dto.amount() != null && amount.signum() <= 0)) {
            throw new ValidationException("amount", "Amount must be greater than zero");
        }
        // only a newly picked account must be open: an old entry on a closed one can still be edited
        AccountEntity from = dto.accountId() != null && (isNew || !dto.accountId().equals(entry.from().getId()))
                ? accounts.open(dto.accountId(), me) : isNew ? accounts.defaultFor(me) : entry.from();
        AccountEntity to = null;
        if (entry.getType() == TransactionType.TRANSFER) {
            to = dto.toAccountId() != null && (isNew || !dto.toAccountId().equals(entry.to().getId()))
                    ? accounts.open(dto.toAccountId(), me) : isNew ? null : entry.to();
            if (to == null || to.getId().equals(from.getId())) {
                throw new ValidationException("toAccountId", "Pick two different accounts for a transfer");
            }
            accounts.lock(me, from, to);
        }
        pay(entry, dto.paymentMethodId(), from);
        entry.post(from, to, amount);
    }

    private void pay(TransactionEntity entry, Long asked, AccountEntity from) {
        if (asked != null) {
            entry.setPaymentMethodId(asked == 0 ? null : asked);
        }
        if (entry.getPaymentMethodId() != null && !accounts.isOn(entry.getPaymentMethodId(), from)) {
            if (asked != null) {
                throw new ValidationException("paymentMethodId", "That card or UPI ID is not on this account");
            }
            entry.setPaymentMethodId(null); // the entry moved to another account
        }
    }

    private CategoryEntity category(Long id, ProfileEntity me, TransactionType type) {
        CategoryEntity category = categories.findByIdAndProfileId(id, me.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", id));
        if (!category.getType().name().equals(type.name())) {
            throw new ValidationException("categoryId", "Category '" + category.getName() + "' is not an "
                    + type.name().toLowerCase() + " category");
        }
        return category;
    }

    // A transfer moves money between two places, so what it was before a change is kept.
    private void keepHistory(TransactionEntity entry) {
        if (entry.getType() != TransactionType.TRANSFER) {
            return;
        }
        jdbc.update("""
                INSERT INTO transaction_history (transaction_id, was)
                SELECT t.id, to_jsonb(t) || jsonb_build_object('entries',
                       (SELECT jsonb_agg(to_jsonb(e)) FROM account_entries e WHERE e.transaction_id = t.id))
                FROM transactions t WHERE t.id = ?""", entry.getId());
    }

    private TransactionDTO toDTO(TransactionEntity entry) {
        CategoryEntity category = entry.getCategory();
        AccountEntity to = entry.to();
        return TransactionDTO.builder()
                .id(entry.getId())
                .type(entry.getType())
                .name(entry.getName())
                .icon(entry.getIcon())
                .categoryId(category != null ? category.getId() : null)
                .categoryName(category != null ? category.getName()
                        : to != null ? entry.from().getName() + " to " + to.getName() : null)
                .amount(entry.amount())
                .date(entry.getDate())
                .accountId(entry.from().getId())
                .toAccountId(to != null ? to.getId() : null)
                .paymentMethodId(entry.getPaymentMethodId())
                .recurringId(entry.getRecurringId())
                .dueDate(entry.getDueDate())
                .requestKey(entry.getRequestKey())
                .referenceNo(entry.getReferenceNo())
                .createdAt(entry.getCreatedAt())
                .build();
    }
}
