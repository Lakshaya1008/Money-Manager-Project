package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.AccountDTO;
import in.lakshayajain.moneymanager.dto.SafeToSpendDTO;
import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.AccountType;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.entity.RecurringEntity;
import in.lakshayajain.moneymanager.entity.TransactionType;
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
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InsightsService {

    private final AccountService accounts;
    private final TransactionService transactions;
    private final RecurringRepository recurring;
    private final Clock clock;

    @Transactional(readOnly = true)
    public SafeToSpendDTO safeToSpend(ProfileEntity me) {
        if (me.getPayday() == null) {
            return SafeToSpendDTO.builder().build();
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate payday = RecurringService.firstFrom(today.plusDays(1), me.getPayday());
        YearMonth previous = YearMonth.from(payday).minusMonths(1);
        LocalDate cycleStart = previous.atDay(Math.min(me.getPayday(), previous.lengthOfMonth()));

        // money you have: never a card
        List<AccountDTO> mine = accounts.list(me.getId());
        Set<Long> counted = mine.stream().filter(a -> a.type() != AccountType.CARD && a.inSafeToSpend())
                .map(AccountDTO::id).collect(Collectors.toSet());
        Set<Long> leftOut = mine.stream().filter(a -> a.type() != AccountType.CARD && !a.inSafeToSpend())
                .map(AccountDTO::id).collect(Collectors.toSet());
        // balances take in entries dated ahead too, and that money has not moved yet
        DateRange ahead = DateRange.of(today.plusDays(1).atStartOfDay(), null);
        BigDecimal money = sum(mine.stream().filter(a -> counted.contains(a.id())).map(AccountDTO::balance).toList())
                .subtract(sum(transactions.search(EnumSet.allOf(TransactionType.class), ahead, "").stream()
                        .map(t -> change(t, counted)).toList()));

        // standing instructions are left out, or rent paid today would be added back as everyday spending
        BigDecimal spentToday = sum(transactions.search(EnumSet.of(TransactionType.EXPENSE), DateRange.day(today), "")
                .stream().filter(t -> t.dueDate() == null && counted.contains(t.accountId()))
                .map(TransactionDTO::amount).toList());

        // what was moved into savings since the last payday no longer needs keeping aside
        DateRange cycle = new DateRange(cycleStart.atStartOfDay(), DateRange.day(today).end());
        BigDecimal moved = sum(transactions.search(EnumSet.of(TransactionType.TRANSFER), cycle, "").stream()
                .map(t -> moved(t, counted, leftOut)).toList());
        BigDecimal target = me.getMonthlySavingsTarget() == null ? BigDecimal.ZERO : me.getMonthlySavingsTarget();
        BigDecimal keep = target.subtract(moved.max(BigDecimal.ZERO)).max(BigDecimal.ZERO);

        List<SafeToSpendDTO.Bill> due = new ArrayList<>();
        BigDecimal expected = BigDecimal.ZERO;
        for (RecurringEntity r : recurring.findMine(me.getId())) {
            // a bill paid from a card or a left-out account does not come out of the money counted here
            if (r.isPaused() || (r.getType() == TransactionType.EXPENSE && !counted.contains(r.getAccount().getId()))) {
                continue;
            }
            // every unpaid date before payday, overdue ones too
            for (LocalDate date = r.getNextDate(); date.isBefore(payday)
                    && (r.getEndDate() == null || !date.isAfter(r.getEndDate()));
                 date = RecurringService.next(date, r.getDayOfMonth())) {
                if (r.getType() == TransactionType.EXPENSE) {
                    due.add(new SafeToSpendDTO.Bill(r.getName(), r.getAmount(), date, date.isBefore(today)));
                } else {
                    expected = expected.add(r.getAmount());
                }
            }
        }
        due.sort(Comparator.comparing(SafeToSpendDTO.Bill::date));
        BigDecimal bills = sum(due.stream().map(SafeToSpendDTO.Bill::amount).toList());

        long days = ChronoUnit.DAYS.between(today, payday);
        return share(money, spentToday, bills, keep, days).payday(payday).due(due).expected(expected).build();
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
