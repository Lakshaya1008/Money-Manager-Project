package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.AccountDTO;
import in.lakshayajain.moneymanager.dto.CashFlowDTO;
import in.lakshayajain.moneymanager.dto.SafeToSpendDTO;
import in.lakshayajain.moneymanager.dto.SubscriptionDTO;
import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.entity.RecurringEntity;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.RecurringRepository;
import in.lakshayajain.moneymanager.util.DateRange;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InsightsService {

    private static final Set<Integer> FORECASTS = Set.of(7, 30, 90);

    private final AccountService accounts;
    private final TransactionService transactions;
    private final RecurringRepository recurring;
    private final MerchantRules rules;
    private final Clock clock;

    /** The money you have: never a card or a person, nor an account left out of safe to spend. */
    private record Money(List<AccountDTO> accounts, Set<Long> counted, Set<Long> leftOut, BigDecimal now,
                         List<TransactionDTO> ahead) {
    }

    /** Something that will move that money: a standing instruction's date, a card bill, or money to pay back. */
    private record Due(String name, BigDecimal amount, LocalDate date, boolean in) {
    }

    @Transactional(readOnly = true)
    public SafeToSpendDTO safeToSpend(ProfileEntity me) {
        if (me.getPayday() == null) {
            return SafeToSpendDTO.builder().build();
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate payday = RecurringService.firstFrom(today.plusDays(1), me.getPayday());
        YearMonth previous = YearMonth.from(payday).minusMonths(1);
        LocalDate cycleStart = previous.atDay(Math.min(me.getPayday(), previous.lengthOfMonth()));
        Money money = money(me, today);
        Set<Long> counted = money.counted();

        // standing instructions are left out, or rent paid today would be added back as everyday spending
        BigDecimal spentToday = sum(transactions.search(EnumSet.of(TransactionType.EXPENSE), DateRange.day(today), "")
                .stream().filter(t -> t.dueDate() == null && counted.contains(t.accountId()))
                .map(TransactionDTO::amount).toList());

        // what was moved into savings since the last payday no longer needs keeping aside
        DateRange cycle = new DateRange(cycleStart.atStartOfDay(), DateRange.day(today).end());
        BigDecimal moved = sum(transactions.search(EnumSet.of(TransactionType.TRANSFER), cycle, "").stream()
                .map(t -> moved(t, counted, money.leftOut())).toList());
        BigDecimal target = me.getMonthlySavingsTarget() == null ? BigDecimal.ZERO : me.getMonthlySavingsTarget();
        BigDecimal keep = target.subtract(moved.max(BigDecimal.ZERO)).max(BigDecimal.ZERO);

        List<SafeToSpendDTO.Bill> due = new ArrayList<>();
        BigDecimal expected = BigDecimal.ZERO;
        // every unpaid date before payday, overdue ones too
        for (Due d : dues(me, money, payday.minusDays(1))) {
            if (d.in()) {
                expected = expected.add(d.amount());
            } else {
                due.add(new SafeToSpendDTO.Bill(d.name(), d.amount(), d.date(), d.date().isBefore(today)));
            }
        }
        BigDecimal bills = sum(due.stream().map(SafeToSpendDTO.Bill::amount).toList());

        long days = ChronoUnit.DAYS.between(today, payday);
        return share(money.now(), spentToday, bills, keep, days).payday(payday).due(due).expected(expected).build();
    }

    /** What the money would be at the end of each of the coming days, from what is already known to be coming. */
    @Transactional(readOnly = true)
    public CashFlowDTO cashFlow(ProfileEntity me, int days) {
        if (!FORECASTS.contains(days)) {
            throw new ValidationException("days", "Days must be 7, 30 or 90");
        }
        LocalDate today = LocalDate.now(clock);
        Money money = money(me, today);
        List<Due> dues = dues(me, money, today.plusDays(days));
        List<CashFlowDTO.Day> rows = new ArrayList<>();
        BigDecimal balance = money.now();
        int next = 0;
        for (int i = 1; i <= days; i++) {
            LocalDate date = today.plusDays(i);
            // sorted by date, so anything overdue or due today falls on the first day
            while (next < dues.size() && !dues.get(next).date().isAfter(date)) {
                Due d = dues.get(next++);
                balance = d.in() ? balance.add(d.amount()) : balance.subtract(d.amount());
            }
            rows.add(new CashFlowDTO.Day(date, balance));
        }
        return new CashFlowDTO(money.now(), rows);
    }

    /** Shops paid about the same, about a month apart, at least three times running, and still going. */
    @Transactional(readOnly = true)
    public List<SubscriptionDTO> subscriptions(ProfileEntity me) {
        LocalDate today = LocalDate.now(clock);
        // one already tracked, by name or because an instruction wrote the entry, is not suggested
        Set<String> skip = rules.notSubscriptions(me.getId());
        recurring.findMine(me.getId()).forEach(r -> skip.add(MerchantRules.key(r.getName())));
        Map<String, List<TransactionDTO>> shops = transactions.search(EnumSet.of(TransactionType.EXPENSE),
                        new DateRange(today.minusMonths(6).atStartOfDay(), DateRange.day(today).end()), "")
                .stream().filter(t -> t.dueDate() == null)
                // a statement's line carries a new number each month
                .collect(Collectors.groupingBy(t -> MerchantRules.key(t.name().replaceAll("[0-9]{4,}", ""))));
        List<SubscriptionDTO> found = new ArrayList<>();
        shops.forEach((shop, list) -> {
            list.sort(Comparator.comparing(TransactionDTO::date)); // oldest first
            TransactionDTO last = list.getLast();
            LocalDate lastDay = last.date().toLocalDate();
            if (!skip.contains(shop) && run(list) >= 3 && !lastDay.isBefore(today.minusDays(33))) {
                found.add(new SubscriptionDTO(last.name(), last.amount(), last.amount().multiply(BigDecimal.valueOf(12)),
                        lastDay.plusMonths(1), last.categoryId(), last.accountId()));
            }
        });
        found.sort(Comparator.comparing(SubscriptionDTO::next));
        return found;
    }

    // how many of the latest payments follow one another a month apart, within a tenth of each other
    private static int run(List<TransactionDTO> list) {
        int run = 1;
        for (int i = list.size() - 1; i > 0; i--, run++) {
            TransactionDTO before = list.get(i - 1);
            TransactionDTO after = list.get(i);
            long gap = ChronoUnit.DAYS.between(before.date().toLocalDate(), after.date().toLocalDate());
            if (gap < 27 || gap > 33 || before.amount().subtract(after.amount()).abs()
                    .compareTo(after.amount().movePointLeft(1)) > 0) {
                break;
            }
        }
        return run;
    }

    private Money money(ProfileEntity me, LocalDate today) {
        List<AccountDTO> mine = accounts.list(me.getId());
        Set<Long> counted = mine.stream().filter(a -> a.type().spendable() && a.inSafeToSpend())
                .map(AccountDTO::id).collect(Collectors.toSet());
        Set<Long> leftOut = mine.stream().filter(a -> a.type().spendable() && !a.inSafeToSpend())
                .map(AccountDTO::id).collect(Collectors.toSet());
        // balances take in entries dated ahead too, and that money has not moved yet
        List<TransactionDTO> ahead = transactions.search(EnumSet.allOf(TransactionType.class),
                DateRange.of(today.plusDays(1).atStartOfDay(), null), "");
        BigDecimal now = sum(mine.stream().filter(a -> counted.contains(a.id())).map(AccountDTO::balance).toList())
                .subtract(changes(ahead, counted));
        return new Money(mine, counted, leftOut, now, ahead);
    }

    private List<Due> dues(ProfileEntity me, Money money, LocalDate last) {
        List<Due> dues = new ArrayList<>();
        for (RecurringEntity r : recurring.findMine(me.getId())) {
            // one paid from, or into, a card or a left-out account does not move the money counted here
            if (r.isPaused() || !money.counted().contains(r.getAccount().getId())) {
                continue;
            }
            for (LocalDate date = r.getNextDate(); !date.isAfter(last)
                    && (r.getEndDate() == null || !date.isAfter(r.getEndDate()));
                 date = RecurringService.next(date, r.getDayOfMonth())) {
                dues.add(new Due(r.getName(), r.getAmount(), date, r.getType() == TransactionType.INCOME));
            }
        }
        for (AccountDTO a : money.accounts()) {
            if (a.bill() != null && !a.archived() && a.bill().unpaid().signum() > 0 && !a.bill().dueDate().isAfter(last)) {
                dues.add(new Due(a.name() + " bill", a.bill().unpaid(), a.bill().dueDate(), false));
            }
            // what you owe a person counts once it has a date to be paid back by
            if (a.dueDate() != null && !a.archived()) {
                LocalDate date = LocalDate.parse(a.dueDate());
                BigDecimal owed = changes(money.ahead(), Set.of(a.id())).subtract(a.balance());
                if (owed.signum() > 0 && !date.isAfter(last)) {
                    dues.add(new Due("Pay back " + a.name(), owed, date, false));
                }
            }
        }
        dues.sort(Comparator.comparing(Due::date));
        return dues;
    }

    // As it stood this morning, so that the figure for a day holds all day and today's spending comes off it.
    static SafeToSpendDTO.SafeToSpendDTOBuilder share(BigDecimal money, BigDecimal spentToday, BigDecimal bills,
                                                      BigDecimal keep, long days) {
        BigDecimal left = money.add(spentToday).subtract(bills).subtract(keep);
        BigDecimal perDay = left.max(BigDecimal.ZERO).divide(BigDecimal.valueOf(days), 0, RoundingMode.DOWN);
        return SafeToSpendDTO.builder().days(days).money(money).spentToday(spentToday).bills(bills).keep(keep)
                .perDay(perDay).leftToday(perDay.subtract(spentToday))
                // short is about the money there now, today's spending gone
                .shortBy(bills.add(keep).subtract(money).max(BigDecimal.ZERO));
    }

    private static BigDecimal changes(List<TransactionDTO> entries, Set<Long> counted) {
        return sum(entries.stream().map(t -> change(t, counted)).toList());
    }

    // what an entry did to the money in the counted accounts
    private static BigDecimal change(TransactionDTO t, Set<Long> counted) {
        BigDecimal change = BigDecimal.ZERO;
        if (counted.contains(t.accountId())) {
            change = t.type() == TransactionType.INCOME ? t.amount() : t.amount().negate();
        }
        return t.toAccountId() != null && counted.contains(t.toAccountId()) ? change.add(t.amount()) : change;
    }

    private static BigDecimal moved(TransactionDTO t, Set<Long> counted, Set<Long> leftOut) {
        if (counted.contains(t.accountId()) && leftOut.contains(t.toAccountId())) {
            return t.amount();
        }
        if (leftOut.contains(t.accountId()) && counted.contains(t.toAccountId())) {
            return t.amount().negate();
        }
        return BigDecimal.ZERO;
    }

    private static BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
