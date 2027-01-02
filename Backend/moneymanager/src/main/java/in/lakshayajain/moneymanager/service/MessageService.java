package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.AccountDTO;
import in.lakshayajain.moneymanager.dto.MessageDTO;
import in.lakshayajain.moneymanager.dto.PaymentMethodDTO;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.CategoryRepository;
import in.lakshayajain.moneymanager.repository.TransactionRepository;
import in.lakshayajain.moneymanager.util.MessageParser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class MessageService {

    private final AccountService accounts;
    private final MerchantRules rules;
    private final CategoryRepository categories;
    private final TransactionRepository transactions;
    private final Clock clock;

    /** Reads the message and saves nothing. */
    @Transactional(readOnly = true)
    public MessageDTO read(String text, ProfileEntity me) {
        if (MessageParser.hasCode(text)) {
            throw new ValidationException("text", "This message has a one-time code. Never paste those anywhere");
        }
        if (MessageParser.hasNotHappened(text)) {
            throw new ValidationException("text", "This message is about a payment that has not been made");
        }
        if (MessageParser.paysACard(text)) {
            throw new ValidationException("text", "This is a card bill payment. Add it with Transfer");
        }
        MessageParser.Parsed found = MessageParser.parse(text);
        TransactionType type = found.moneyIn() ? TransactionType.INCOME : TransactionType.EXPENSE;

        Long accountId = null;
        Long paymentMethodId = null;
        if (found.last4() != null) {
            for (AccountDTO account : accounts.list(me.getId())) {
                if (account.archived()) {
                    continue;
                }
                if (found.last4().equals(account.last4())) {
                    accountId = account.id();
                }
                for (PaymentMethodDTO method : account.paymentMethods()) {
                    if (found.last4().equals(method.last4())) {
                        accountId = account.id();
                        paymentMethodId = method.id();
                    }
                }
            }
        }

        Long categoryId = found.merchant() == null ? null : rules.categoryOf(me.getId(), found.merchant());
        if (categoryId != null && categories.findByIdAndProfileId(categoryId, me.getId())
                .filter(c -> c.getType().name().equals(type.name())).isEmpty()) {
            categoryId = null;
        }
        // a date ahead is a due date, not the day of the payment
        LocalDate date = found.date() == null || found.date().isAfter(LocalDate.now(clock)) ? null : found.date();
        boolean saved = found.referenceNo() != null
                && transactions.existsByProfileIdAndReferenceNo(me.getId(), found.referenceNo());
        return new MessageDTO(type, found.amount(), found.merchant(), date, found.referenceNo(), accountId,
                paymentMethodId, categoryId, saved);
    }
}
