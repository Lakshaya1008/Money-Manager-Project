package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.AccountDTO;
import in.lakshayajain.moneymanager.dto.CardBillDTO;
import in.lakshayajain.moneymanager.dto.PaymentMethodDTO;
import in.lakshayajain.moneymanager.entity.AccountEntity;
import in.lakshayajain.moneymanager.entity.AccountType;
import in.lakshayajain.moneymanager.entity.PaymentMethodEntity;
import in.lakshayajain.moneymanager.entity.PaymentMethodType;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.AccountRepository;
import in.lakshayajain.moneymanager.repository.PaymentMethodRepository;
import in.lakshayajain.moneymanager.repository.RecurringRepository;
import in.lakshayajain.moneymanager.util.DateRange;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountService {

    static final int MAX_ACCOUNTS = 100; // people lent to or borrowed from count too
    static final int MAX_PAYMENT_METHODS = 20; // per account

    private final AccountRepository accounts;
    private final PaymentMethodRepository paymentMethods;
    private final RecurringRepository recurring;
    private final Clock clock;

    /** The one access check: an account that is this user's and not closed. */
    public AccountEntity open(Long id, ProfileEntity me) {
        return accounts.findByIdAndProfileId(id, me.getId())
                .filter(a -> !a.isArchived())
                .orElseThrow(() -> new ResourceNotFoundException("Account", id));
    }

    public AccountEntity defaultFor(ProfileEntity me) {
        // missing only for an account activated by the old server after the upgrade had run
        return accounts.findByProfileIdAndIsDefaultTrue(me.getId()).orElseGet(() -> accounts.save(cash(me)));
    }

    /** Holds both rows until the transfer is saved. */
    public void lock(ProfileEntity me, AccountEntity from, AccountEntity to) {
        accounts.lock(me.getId(), List.of(from.getId(), to.getId()));
    }

    /** Holds the row until the work that reads its entries is saved. */
    public void hold(ProfileEntity me, Long accountId) {
        accounts.lock(me.getId(), List.of(accountId));
    }

    /** Every account makes sense only with cash to start from. */
    public void createFirst(ProfileEntity profile) {
        if (!accounts.existsByProfileId(profile.getId())) {
            accounts.save(cash(profile));
        }
    }

    private static AccountEntity cash(ProfileEntity profile) {
        return AccountEntity.builder().profile(profile).name("Cash").type(AccountType.CASH).isDefault(true).build();
    }

    @Transactional(readOnly = true)
    public List<AccountDTO> list(Long profileId) {
        Map<Long, BigDecimal> sums = sums(profileId);
        Map<Long, List<PaymentMethodDTO>> methods = paymentMethods.findByAccountProfileIdOrderById(profileId).stream()
                .collect(Collectors.groupingBy(m -> m.getAccount().getId(),
                        Collectors.mapping(AccountService::toDTO, Collectors.toList())));
        return accounts.findByProfileIdOrderById(profileId).stream()
                .map(a -> toDTO(a, sums.getOrDefault(a.getId(), BigDecimal.ZERO), methods.getOrDefault(a.getId(), List.of()),
                        bill(a)))
                .toList();
    }

    // The bill made on the last statement day that has ended, less what has been paid into the card since.
    private CardBillDTO bill(AccountEntity card) {
        if (card.getType() != AccountType.CARD || card.getStatementDay() == null || card.getDueDay() == null) {
            return null;
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate statement = lastStatement(today, card.getStatementDay());
        Object[] sums = accounts.statementSums(card.getId(), DateRange.day(statement).end(), DateRange.day(today).end())
                .get(0);
        // a card's balance is below zero by what is owed
        BigDecimal owed = card.getOpeningBalance().add((BigDecimal) sums[0]).negate();
        BigDecimal paid = (BigDecimal) sums[1];
        BigDecimal unpaid = owed.subtract(paid).max(BigDecimal.ZERO);
        // typed on the statement day it is the new statement's; what is left of it is never more than the bill
        BigDecimal minimum = card.getMinimumDue() == null || card.getMinimumDueOn().isBefore(statement) ? null
                : card.getMinimumDue().subtract(paid).min(unpaid);
        return new CardBillDTO(statement, RecurringService.firstFrom(statement.plusDays(1), card.getDueDay()), unpaid,
                minimum != null && minimum.signum() > 0 ? minimum : null);
    }

    // the latest statement day that has ended; a day past a month's end means its last day
    static LocalDate lastStatement(LocalDate today, int day) {
        YearMonth month = YearMonth.from(today);
        LocalDate statement = month.atDay(Math.min(day, month.lengthOfMonth()));
        if (statement.isBefore(today)) {
            return statement;
        }
        YearMonth before = month.minusMonths(1);
        return before.atDay(Math.min(day, before.lengthOfMonth()));
    }

    /**
     * Card bills, and money you owe a person by a date, due within the given days and not mailed about yet; a
     * profile id of 0 means everyone's.
     */
    public List<RecurringService.Bill> billsComingUp(long profileId, int days) {
        LocalDate today = LocalDate.now(clock);
        List<RecurringService.Bill> coming = new ArrayList<>();
        for (AccountEntity card : accounts.findBillingCards(profileId)) {
            CardBillDTO bill = bill(card);
            if (bill != null) {
                comingUp(coming, card, "Credit card bill", bill.unpaid(), bill.dueDate(), today, days);
            }
        }
        for (AccountEntity person : accounts.findDuePeople(profileId)) {
            comingUp(coming, person, "Money you owe", balance(person).negate(), person.getDueDate(), today, days);
        }
        return coming;
    }

    private static void comingUp(List<RecurringService.Bill> coming, AccountEntity account, String what, BigDecimal owed,
                                 LocalDate due, LocalDate today, int days) {
        if (owed.signum() > 0 && !due.isBefore(today) && !due.isAfter(today.plusDays(days))
                && !due.equals(account.getRemindedFor())) {
            coming.add(new RecurringService.Bill(null, account.getId(), account.getProfile().getId(), account.getName(),
                    what, owed, false, due));
        }
    }

    public void reminded(Long accountId, LocalDate due) {
        accounts.markReminded(accountId, due);
    }

    @Transactional
    public AccountDTO add(AccountDTO dto, ProfileEntity me) {
        if (dto.requestKey() != null) { // a retry of a save that got through
            var done = accounts.findByProfileIdAndRequestKey(me.getId(), dto.requestKey());
            if (done.isPresent()) {
                return list(me.getId()).stream().filter(a -> a.id().equals(done.get().getId())).findFirst().orElseThrow();
            }
        }
        if (dto.type() == null) {
            throw new ValidationException("type", "Type is required: cash, bank, wallet, card or person");
        }
        if (dto.name() == null) {
            throw new ValidationException("name", "Name is required");
        }
        if (dto.type() == AccountType.PERSON) {
            var closed = accounts.findByProfileIdOrderById(me.getId()).stream()
                    .filter(a -> a.getType() == AccountType.PERSON && a.isArchived()
                            && a.getName().equalsIgnoreCase(dto.name().trim()))
                    .findFirst();
            if (closed.isPresent()) {
                return reopen(closed.get(), dto, me);
            }
        }
        if (accounts.countByProfileId(me.getId()) >= MAX_ACCOUNTS) {
            throw new ValidationException("name", "You have reached the limit of " + MAX_ACCOUNTS + " accounts");
        }
        AccountEntity account = AccountEntity.builder().profile(me).type(dto.type()).requestKey(dto.requestKey()).build();
        apply(account, dto, BigDecimal.ZERO);
        AccountEntity saved = accounts.save(account);
        return toDTO(saved, BigDecimal.ZERO, List.of(), bill(saved));
    }

    private AccountDTO reopen(AccountEntity person, AccountDTO dto, ProfileEntity me) {
        person.setArchived(false);
        person.setRequestKey(dto.requestKey()); // so that sending this again finds them, and adds no second one
        forgetDate(person);
        apply(person, dto, sums(me.getId()).getOrDefault(person.getId(), BigDecimal.ZERO));
        return list(me.getId()).stream().filter(a -> a.id().equals(person.getId())).findFirst().orElseThrow();
    }

    /**
     * Called before entries change, and what it returns is run after. A date to pay back by belongs to one debt: it
     * goes once that debt is paid off or turns the other way round.
     */
    public Runnable keepingDates(ProfileEntity me, Long... ids) {
        Map<AccountEntity, Integer> sides = new HashMap<>();
        for (Long id : ids) {
            if (id != null) {
                accounts.findByIdAndProfileId(id, me.getId()).filter(a -> a.getType() == AccountType.PERSON)
                        .ifPresent(a -> sides.put(a, balance(a).signum()));
            }
        }
        return () -> sides.forEach((person, side) -> {
            if (side != 0 && balance(person).signum() != side) {
                forgetDate(person);
            }
        });
    }

    // what it stands at today: entries dated ahead have not happened yet
    private BigDecimal balance(AccountEntity account) {
        LocalDateTime now = DateRange.day(LocalDate.now(clock)).end();
        return account.getOpeningBalance().add((BigDecimal) accounts.statementSums(account.getId(), now, now).get(0)[0]);
    }

    private static void forgetDate(AccountEntity person) {
        person.setDueDate(null);
        person.setRemindedFor(null);
    }

    @Transactional
    public void update(Long id, AccountDTO dto, ProfileEntity me) {
        AccountEntity account = open(id, me);
        if (dto.type() != null && dto.type() != account.getType()) {
            throw new ValidationException("type", "The type of an account cannot be changed");
        }
        apply(account, dto, sums(me.getId()).getOrDefault(id, BigDecimal.ZERO));
    }

    /** An account with entries is closed, so that they stay; an unused one is removed. */
    @Transactional
    public void close(Long id, ProfileEntity me) {
        accounts.lock(me.getId(), List.of(id)); // closing and choosing the default wait for each other
        AccountEntity account = open(id, me);
        if (account.isDefault()) {
            throw new ValidationException("account", "Make another account the default first");
        }
        if (recurring.existsByAccountId(id)) {
            throw new ValidationException("account", "A standing instruction uses it. Change or delete that first");
        }
        Map<Long, BigDecimal> sums = sums(me.getId());
        if (account.getOpeningBalance().add(sums.getOrDefault(id, BigDecimal.ZERO)).signum() != 0) {
            throw new ValidationException("account", "Move its money out, or set its balance to 0, before closing it");
        }
        if (sums.containsKey(id)) {
            account.setArchived(true);
        } else {
            accounts.delete(account);
        }
    }

    @Transactional
    public void makeDefault(Long id, ProfileEntity me) {
        accounts.lock(me.getId(), List.of(id));
        AccountEntity account = open(id, me);
        if (account.getType() == AccountType.PERSON) {
            throw new ValidationException("account", "A person cannot be the default account");
        }
        accounts.findByProfileIdAndIsDefaultTrue(me.getId()).ifPresent(old -> old.setDefault(false));
        accounts.flush(); // only one row may be the default, even for a moment
        account.setDefault(true);
    }

    @Transactional
    public PaymentMethodDTO addPaymentMethod(Long accountId, PaymentMethodDTO dto, ProfileEntity me) {
        AccountEntity account = open(accountId, me);
        if (dto.requestKey() != null) {
            var done = paymentMethods.findByAccountIdAndRequestKey(accountId, dto.requestKey());
            if (done.isPresent()) {
                return toDTO(done.get());
            }
        }
        boolean fits = account.getType() == AccountType.BANK
                || (account.getType() == AccountType.WALLET && dto.type() == PaymentMethodType.UPI);
        if (!fits) {
            throw new ValidationException("type", "A debit card belongs to a bank account, and UPI to a bank or wallet");
        }
        if (paymentMethods.countByAccountId(accountId) >= MAX_PAYMENT_METHODS) {
            throw new ValidationException("type", "An account can have " + MAX_PAYMENT_METHODS + " cards and UPI IDs");
        }
        return toDTO(paymentMethods.save(PaymentMethodEntity.builder().account(account).type(dto.type())
                .label(dto.label().trim()).last4(blankToNull(dto.last4())).requestKey(dto.requestKey()).build()));
    }

    @Transactional
    public void removePaymentMethod(Long id, ProfileEntity me) {
        paymentMethods.delete(paymentMethods.findByIdAndAccountProfileId(id, me.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Card or UPI", id)));
    }

    public boolean isOn(Long paymentMethodId, AccountEntity account) {
        return paymentMethods.existsByIdAndAccountId(paymentMethodId, account.getId());
    }

    // sum: what the account's entries add up to, to turn today's balance into a starting one
    private void apply(AccountEntity account, AccountDTO dto, BigDecimal sum) {
        if (dto.name() != null) {
            if (dto.name().isBlank()) {
                throw new ValidationException("name", "Name is required");
            }
            account.setName(dto.name().trim());
        }
        if (dto.last4() != null && account.getType() != AccountType.PERSON) {
            account.setLast4(blankToNull(dto.last4()));
        }
        if (dto.creditLimit() != null && account.getType() == AccountType.CARD) {
            account.setCreditLimit(dto.creditLimit().signum() == 0 ? null : dto.creditLimit());
        }
        if (dto.balance() != null && account.getType() == AccountType.PERSON) {
            int side = account.getOpeningBalance().add(sum).signum();
            if (side != 0 && dto.balance().signum() != side) {
                forgetDate(account); // a date typed with this change is set below
            }
        }
        if (dto.balance() != null) {
            account.setOpeningBalance(dto.balance().subtract(sum));
        }
        if (dto.inSafeToSpend() != null) {
            account.setInSafeToSpend(dto.inSafeToSpend());
        }
        if (account.getType() == AccountType.PERSON && dto.dueDate() != null) {
            account.setDueDate(date(dto.dueDate()));
        }
        if (account.getType() == AccountType.CARD) {
            if (dto.statementDay() != null) {
                account.setStatementDay(dto.statementDay() == 0 ? null : dto.statementDay());
            }
            if (dto.dueDay() != null) {
                account.setDueDay(dto.dueDay() == 0 ? null : dto.dueDay());
            }
            if (dto.minimumDue() != null) {
                account.setMinimumDue(dto.minimumDue().signum() == 0 ? null : dto.minimumDue());
                account.setMinimumDueOn(LocalDate.now(clock));
            }
        }
    }

    // empty takes the date off
    private static LocalDate date(String text) {
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new ValidationException("dueDate", "That date does not exist");
        }
    }

    private Map<Long, BigDecimal> sums(Long profileId) {
        return accounts.entrySums(profileId).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (BigDecimal) row[1]));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }

    private static PaymentMethodDTO toDTO(PaymentMethodEntity m) {
        return new PaymentMethodDTO(m.getId(), m.getType(), m.getLabel(), m.getLast4(), m.getRequestKey());
    }

    private static AccountDTO toDTO(AccountEntity a, BigDecimal sum, List<PaymentMethodDTO> methods, CardBillDTO bill) {
        return AccountDTO.builder().id(a.getId()).name(a.getName()).type(a.getType()).last4(a.getLast4())
                .openingBalance(a.getOpeningBalance()).balance(a.getOpeningBalance().add(sum))
                .creditLimit(a.getCreditLimit()).isDefault(a.isDefault()).archived(a.isArchived())
                .inSafeToSpend(a.isInSafeToSpend()).statementDay(a.getStatementDay()).dueDay(a.getDueDay())
                .minimumDue(a.getMinimumDue()).bill(bill)
                .dueDate(a.getDueDate() == null ? null : a.getDueDate().toString()).importColumns(a.getImportColumns()).paymentMethods(methods).requestKey(a.getRequestKey()).build();
    }
}
