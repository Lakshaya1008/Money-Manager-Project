package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.config.TimeConfig;
import in.lakshayajain.moneymanager.dto.RecurringDTO;
import in.lakshayajain.moneymanager.entity.CategoryEntity;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.entity.RecurringEntity;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.CategoryRepository;
import in.lakshayajain.moneymanager.repository.RecurringRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class RecurringService {

    static final int MAX_INSTRUCTIONS = 100;

    private final RecurringRepository recurring;
    private final CategoryRepository categories;
    private final AccountService accounts;
    private final TransactionService transactions;
    private final TransactionTemplate tx;
    private final Clock clock;

    @Value("${app.scheduling.enabled:true}")
    private boolean schedulingEnabled;

    /** The same day next month, or its last day: the 31st falls on 28 February and goes back to 31 in March. */
    static LocalDate next(LocalDate from, int day) {
        YearMonth month = YearMonth.from(from).plusMonths(1);
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }

    /** The first such day on or after {@code from}. */
    static LocalDate firstFrom(LocalDate from, int day) {
        YearMonth month = YearMonth.from(from);
        LocalDate here = month.atDay(Math.min(day, month.lengthOfMonth()));
        return here.isBefore(from) ? next(here, day) : here;
    }

    // Past its last date: nothing more will be written.
    private static boolean ended(RecurringEntity r) {
        return r.getEndDate() != null && r.getNextDate().isAfter(r.getEndDate());
    }

    /** A bill to be mailed about. */
    public record Bill(Long instructionId, Long accountId, Long profileId, String name, String category,
                       BigDecimal amount, boolean asks, LocalDate due) {
    }

    /** Bills due within the given days that have not been mailed about; a profile id of 0 means everyone's. */
    @Transactional(readOnly = true)
    public List<Bill> billsComingUp(long profileId, int days) {
        LocalDate today = today();
        List<Bill> bills = new ArrayList<>();
        for (RecurringEntity r : recurring.findBills(profileId)) {
            // a month that was never recorded stays where it is, but the next one still comes round
            LocalDate due = r.getNextDate().isBefore(today) ? firstFrom(today, r.getDayOfMonth()) : r.getNextDate();
            boolean over = r.getEndDate() != null && due.isAfter(r.getEndDate());
            if (!over && !due.isAfter(today.plusDays(days)) && !due.equals(r.getRemindedFor())) {
                bills.add(new Bill(r.getId(), null, r.getProfile().getId(), r.getName(), r.getCategory().getName(),
                        r.getAmount(), r.isAskAmount(), due));
            }
        }
        bills.addAll(accounts.billsComingUp(profileId, days));
        return bills;
    }

    @Transactional
    public void reminded(List<Bill> bills) {
        bills.forEach(bill -> {
            if (bill.accountId() != null) {
                accounts.reminded(bill.accountId(), bill.due());
            } else {
                recurring.markReminded(bill.instructionId(), bill.due());
            }
        });
    }

    @Transactional(readOnly = true)
    public List<RecurringDTO> list(ProfileEntity me) {
        return recurring.findMine(me.getId()).stream().map(RecurringService::toDTO).toList();
    }

    @Transactional
    public RecurringDTO add(RecurringDTO dto, ProfileEntity me) {
        if (dto.requestKey() != null) { // a retry of a save that got through
            var done = recurring.findByProfileIdAndRequestKey(me.getId(), dto.requestKey());
            if (done.isPresent()) {
                return toDTO(done.get());
            }
        }
        if (recurring.countByProfileId(me.getId()) >= MAX_INSTRUCTIONS) {
            throw new ValidationException("name", "You have reached the limit of " + MAX_INSTRUCTIONS + " instructions");
        }
        RecurringEntity instruction = new RecurringEntity();
        instruction.setProfile(me);
        instruction.setRequestKey(dto.requestKey());
        apply(instruction, dto, me);
        return toDTO(recurring.save(instruction));
    }

    /** Changes future entries only. */
    @Transactional
    public RecurringDTO update(Long id, RecurringDTO dto, ProfileEntity me) {
        RecurringEntity instruction = mine(id, me);
        apply(instruction, dto, me);
        return toDTO(instruction);
    }

    /** Past entries stay. */
    @Transactional
    public void delete(Long id, ProfileEntity me) {
        recurring.delete(mine(id, me));
    }

    /** Months that pass while paused are not added afterwards. */
    @Transactional
    public void pause(Long id, boolean paused, ProfileEntity me) {
        RecurringEntity instruction = mine(id, me);
        // pausing would drop a month that was due before the pause
        if (paused && instruction.isAskAmount() && !ended(instruction) && !instruction.getNextDate().isAfter(today())) {
            throw new ValidationException("paused", "Record or skip the waiting month first");
        }
        if (instruction.isPaused() && !paused && instruction.getNextDate().isBefore(today())) {
            instruction.setNextDate(firstFrom(today(), instruction.getDayOfMonth()));
            instruction.setLastError(null);
        }
        instruction.setPaused(paused);
    }

    /**
     * Records, or skips, a bill whose amount had to be typed. The due date says which month is meant, so that
     * a second press does nothing.
     */
    @Transactional
    public void settle(Long id, LocalDate due, BigDecimal amount, ProfileEntity me) {
        RecurringEntity instruction = mine(id, me);
        if (!instruction.getNextDate().equals(due) || due.isAfter(today()) || instruction.isPaused() || ended(instruction)) {
            throw new ValidationException("dueDate", "That month is already dealt with, or is not due yet");
        }
        if (amount != null) {
            transactions.addDue(instruction, amount, due);
        }
        instruction.setNextDate(next(due, instruction.getDayOfMonth()));
        instruction.setLastError(null);
    }

    /** Runs just after midnight, and when a sleeping server wakes. */
    @Scheduled(cron = "0 10 0 * * *", zone = TimeConfig.ZONE)
    @SchedulerLock(name = "recurring")
    public void addDue() {
        for (Long id : recurring.dueIds(today())) {
            try {
                // each entry in its own database transaction, until it has caught up
                while (Boolean.TRUE.equals(tx.execute(s -> addOne(id)))) {
                    log.debug("Added an entry for standing instruction {}", id);
                }
            } catch (Exception e) {
                log.warn("Standing instruction {} failed: {}", id, e.getMessage());
                tx.executeWithoutResult(s -> recurring.lock(id)
                        .ifPresent(r -> r.setLastError("Could not add this month's entry. It will be tried again.")));
            }
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void addWhatWasMissed() {
        if (schedulingEnabled) {
            addDue();
        }
    }

    private boolean addOne(Long id) {
        RecurringEntity r = recurring.lock(id).orElse(null);
        if (r == null || r.isPaused() || r.isAskAmount() || r.getNextDate().isAfter(today())
                || (r.getEndDate() != null && r.getNextDate().isAfter(r.getEndDate()))) {
            return false;
        }
        transactions.addDue(r, r.getAmount(), r.getNextDate());
        r.setNextDate(next(r.getNextDate(), r.getDayOfMonth()));
        r.setLastError(null);
        return true;
    }

    private void apply(RecurringEntity instruction, RecurringDTO dto, ProfileEntity me) {
        if (dto.type() == TransactionType.TRANSFER) {
            throw new ValidationException("type", "Pick money in or money out");
        }
        CategoryEntity category = categories.findByIdAndProfileId(dto.categoryId(), me.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", dto.categoryId()));
        if (!category.getType().name().equals(dto.type().name())) {
            throw new ValidationException("categoryId", "Category '" + category.getName() + "' is not an "
                    + dto.type().name().toLowerCase() + " category");
        }
        instruction.setName(dto.name().trim());
        instruction.setType(dto.type());
        instruction.setAmount(dto.amount());
        instruction.setCategory(category);
        instruction.setAccount(accounts.open(dto.accountId(), me));
        instruction.setAskAmount(Boolean.TRUE.equals(dto.askAmount()));
        schedule(instruction, dto.dayOfMonth(), dto.endDate());
    }

    private void schedule(RecurringEntity instruction, int day, LocalDate endDate) {
        LocalDate before = instruction.getNextDate();
        boolean isNew = before == null;
        boolean dayChanged = !isNew && instruction.getDayOfMonth() != day;
        boolean endChanged = !Objects.equals(instruction.getEndDate(), endDate);
        boolean reopened = !isNew && ended(instruction) && endChanged;
        instruction.setDayOfMonth(day);
        if (isNew || reopened) {
            // after today, so that saving never adds an entry on the spot, and nothing for the time it had ended
            instruction.setNextDate(firstFrom(today().plusDays(1), day));
        } else if (dayChanged) {
            // the new day applies to the month not yet recorded; if it has passed there, from the month after
            YearMonth month = YearMonth.from(before);
            LocalDate moved = month.atDay(Math.min(day, month.lengthOfMonth()));
            if (moved.isAfter(today())) {
                instruction.setNextDate(moved);
            }
        }
        if ((isNew || dayChanged || endChanged) && endDate != null && endDate.isBefore(instruction.getNextDate())) {
            throw new ValidationException("endDate", "The end date is before the next entry");
        }
        instruction.setEndDate(endDate);
        if (!instruction.getNextDate().equals(before)) {
            instruction.setLastError(null);
        }
    }

    private RecurringEntity mine(Long id, ProfileEntity me) {
        return recurring.lock(id).filter(r -> r.getProfile().getId().equals(me.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Standing instruction", id));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static RecurringDTO toDTO(RecurringEntity r) {
        return RecurringDTO.builder().id(r.getId()).name(r.getName()).type(r.getType()).amount(r.getAmount())
                .categoryId(r.getCategory().getId()).categoryName(r.getCategory().getName())
                .accountId(r.getAccount().getId()).accountName(r.getAccount().getName())
                .dayOfMonth(r.getDayOfMonth()).nextDate(r.getNextDate()).endDate(r.getEndDate())
                .paused(r.isPaused()).askAmount(r.isAskAmount()).lastError(r.getLastError())
                .requestKey(r.getRequestKey()).build();
    }
}
