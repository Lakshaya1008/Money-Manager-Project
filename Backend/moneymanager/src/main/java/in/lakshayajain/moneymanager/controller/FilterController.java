package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.FilterDTO;
import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.service.TransactionService;
import in.lakshayajain.moneymanager.util.DateRange;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@RestController
@RequiredArgsConstructor
@RequestMapping("/filter")
public class FilterController {

    private final TransactionService transactions;

    @PostMapping
    public List<TransactionDTO> filter(@RequestBody FilterDTO filter) {
        int page = filter.getPage() == null ? 0 : Math.max(filter.getPage(), 0);
        int size = filter.getSize() == null ? 100 : Math.min(Math.max(filter.getSize(), 1), 500);
        var sorted = TransactionService.page(page, size,
                Objects.requireNonNullElse(filter.getSortField(), "date"),
                Objects.requireNonNullElse(filter.getSortOrder(), "asc"));
        return transactions.search(types(filter.getType()),
                Objects.requireNonNullElse(filter.getAccountId(), 0L),
                DateRange.of(filter.getStartDate(), filter.getEndDate()),
                Objects.requireNonNullElse(filter.getKeyword(), ""), sorted);
    }

    /** income, expense or transfer; nothing means every kind. */
    static EnumSet<TransactionType> types(String type) {
        if (type == null || type.isBlank()) {
            return EnumSet.allOf(TransactionType.class);
        }
        try {
            return EnumSet.of(TransactionType.valueOf(type.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("type", "Invalid filter type '" + type
                    + "'. Valid values are: 'income', 'expense', 'transfer' or empty for all");
        }
    }
}
