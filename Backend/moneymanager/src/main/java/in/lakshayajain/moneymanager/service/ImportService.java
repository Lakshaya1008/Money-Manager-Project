package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.dto.ImportDTO;
import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.AccountEntity;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.TransactionRepository;
import in.lakshayajain.moneymanager.util.DateRange;
import in.lakshayajain.moneymanager.util.Reference;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A bank statement's rows wait in their own table; only the ones the person picks become entries. */
@Service
@RequiredArgsConstructor
public class ImportService {

    static final int DAYS_APART = 2;
    static final int KEEP_DAYS = 30;
    static final int MAX_ROWS = 1_000; // what one confirmation can add in good time

    private final JdbcTemplate jdbc;
    private final AccountService accounts;
    private final TransactionService transactions;
    private final TransactionRepository entries;
    private final MerchantRules rules;
    private final Clock clock;

    private record Batch(long id, long accountId, boolean open) {
    }

    private record Line(long id, LocalDate date, BigDecimal amount, String description, String reference) {
    }

    /** Starts over if the same file is still waiting; refuses one that has been imported. */
    @Transactional
    public long start(ImportDTO.Start asked, ProfileEntity me) {
        AccountEntity account = accounts.open(asked.accountId(), me);
        jdbc.update("""
                INSERT INTO import_batches (account_id, file_hash, created_at) VALUES (?, ?, ?)
                ON CONFLICT (account_id, file_hash) DO NOTHING""",
                account.getId(), asked.fileHash(), LocalDateTime.now(clock));
        Batch batch = jdbc.queryForObject(
                "SELECT id, account_id, status FROM import_batches WHERE account_id = ? AND file_hash = ? FOR UPDATE",
                (row, i) -> new Batch(row.getLong(1), row.getLong(2), "OPEN".equals(row.getString(3))),
                account.getId(), asked.fileHash());
        if (!batch.open()) {
            throw new ValidationException("fileHash", "This file has already been imported");
        }
        jdbc.update("DELETE FROM import_rows WHERE batch_id = ?", batch.id());
        jdbc.update("UPDATE import_batches SET created_at = ? WHERE id = ?", LocalDateTime.now(clock), batch.id());
        account.setImportColumns(asked.columns());
        return batch.id();
    }

    @Transactional
    public void add(long id, ImportDTO.Rows rows, ProfileEntity me) {
        if (!mine(id, me).open()) {
            throw new ValidationException("rows", "This file has already been imported");
        }
        LocalDate last = LocalDate.now(clock).plusYears(1);
        if (rows.rows().stream().anyMatch(r -> r.date().getYear() < 1990 || r.date().isAfter(last))) {
            throw new ValidationException("rows", "A row has a date that cannot be right. Check the date column");
        }
        jdbc.batchUpdate("""
                INSERT INTO import_rows (batch_id, line, date, amount, description, reference_no)
                VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (batch_id, line) DO NOTHING""",
                rows.rows().stream().filter(r -> r.amount().signum() != 0).map(r -> new Object[]{id, r.line(), r.date(),
                        r.amount(), blankToNull(r.description()), Reference.of(r.referenceNo())}).toList());
        if (jdbc.queryForObject("SELECT count(*) FROM import_rows WHERE batch_id = ?", Integer.class, id) > MAX_ROWS) {
            throw new ValidationException("rows", "A file can have up to " + MAX_ROWS + " rows. Split it by month");
        }
    }

    /** Each row against the account's entries: already there, new, or for the person to judge. */
    @Transactional(readOnly = true)
    public List<ImportDTO.Found> rows(long id, ProfileEntity me) {
        Batch batch = mine(id, me);
        List<Line> lines = jdbc.query(
                "SELECT id, date, amount, description, reference_no FROM import_rows WHERE batch_id = ? ORDER BY line",
                (row, i) -> new Line(row.getLong(1), row.getDate(2).toLocalDate(), row.getBigDecimal(3),
                        row.getString(4), row.getString(5)),
                id);
        List<TransactionDTO> there = transactions.search(EnumSet.allOf(TransactionType.class), batch.accountId(),
                DateRange.of(null, null), "");

        Map<Long, ImportDTO.Status> status = new HashMap<>();
        Set<Long> claimed = new HashSet<>();
        // the bank's own number settles it first: on this account, for the same money
        for (Line line : lines) {
            if (line.reference() != null) {
                there.stream().filter(t -> !claimed.contains(t.id()) && line.reference().equals(t.referenceNo())
                                && signed(t, batch.accountId()).compareTo(line.amount()) == 0)
                        .findFirst().ifPresent(t -> {
                            claimed.add(t.id());
                            status.put(line.id(), ImportDTO.Status.MATCHED);
                        });
            }
        }
        // then the same money within two days; an entry two rows want is nobody's until the person says
        Map<Long, Long> only = new HashMap<>(); // row -> its single candidate
        Map<Long, Integer> wanted = new HashMap<>(); // entry -> rows whose single candidate it is
        for (Line line : lines) {
            if (status.containsKey(line.id())) {
                continue;
            }
            // the number is in the passbook for another amount or account: a fee, a refund, the other side of a transfer
            if (line.reference() != null && entries.existsByProfileIdAndReferenceNo(me.getId(), line.reference())) {
                status.put(line.id(), ImportDTO.Status.UNCLEAR);
                continue;
            }
            List<TransactionDTO> candidates = there.stream()
                    .filter(t -> !claimed.contains(t.id()) && signed(t, batch.accountId()).compareTo(line.amount()) == 0
                            && Math.abs(ChronoUnit.DAYS.between(t.date().toLocalDate(), line.date())) <= DAYS_APART)
                    .toList();
            // two different numbers may or may not be one payment, so that is not for this to decide
            if (candidates.size() == 1 && (line.reference() == null || candidates.getFirst().referenceNo() == null)) {
                only.put(line.id(), candidates.getFirst().id());
                wanted.merge(candidates.getFirst().id(), 1, Integer::sum);
            } else {
                status.put(line.id(), candidates.isEmpty() ? ImportDTO.Status.NEW : ImportDTO.Status.UNCLEAR);
            }
        }
        only.forEach((line, entry) -> status.put(line,
                wanted.get(entry) == 1 ? ImportDTO.Status.MATCHED : ImportDTO.Status.UNCLEAR));

        return lines.stream().map(line -> new ImportDTO.Found(line.id(), line.date(), line.amount(), line.description(),
                status.get(line.id()),
                line.description() == null ? null : rules.categoryIn(me.getId(), line.description()))).toList();
    }

    /** The picked rows become entries, all or none, and the file cannot be imported again. */
    @Transactional
    public int confirm(long id, ImportDTO.Confirm picked, ProfileEntity me) {
        Batch batch = mine(id, me);
        accounts.hold(me, batch.accountId()); // two files for one account are added one after the other
        Map<Long, ImportDTO.Found> found = new HashMap<>();
        rows(id, me).forEach(row -> found.put(row.id(), row));
        Map<Long, String> references = new HashMap<>();
        jdbc.query("SELECT id, reference_no FROM import_rows WHERE batch_id = ? AND reference_no IS NOT NULL",
                row -> {
                    references.put(row.getLong(1), row.getString(2));
                }, id);
        // first: a second confirm at the same moment waits here and then finds nothing open
        if (jdbc.update("UPDATE import_batches SET status = 'DONE' WHERE id = ? AND status = 'OPEN'", id) == 0) {
            throw new ValidationException("rows", "This file has already been imported");
        }
        Set<Long> seen = new HashSet<>();
        Set<String> used = new HashSet<>();
        int added = 0;
        for (ImportDTO.Pick pick : picked.rows()) {
            ImportDTO.Found row = found.get(pick.id());
            if (row == null || !seen.add(pick.id()) || row.status() == ImportDTO.Status.MATCHED) {
                throw new ValidationException("rows", "One of the picked rows is no longer new. Check the file again");
            }
            String description = row.description() == null ? "Bank statement" : row.description();
            String reference = references.get(row.id());
            transactions.add(TransactionDTO.builder()
                    .type(row.amount().signum() < 0 ? TransactionType.EXPENSE : TransactionType.INCOME)
                    .name(description)
                    .amount(row.amount().abs())
                    .date(row.date().atStartOfDay())
                    .accountId(batch.accountId())
                    .categoryId(pick.categoryId() != null ? pick.categoryId() : row.categoryId())
                    // lines of one payment, such as its fee, share a number: only the first keeps it
                    .referenceNo(reference != null && used.add(reference)
                            && !entries.existsByProfileIdAndReferenceNo(me.getId(), reference) ? reference : null)
                    .build());
            added++;
        }
        return added;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 30 3 * * *", zone = in.lakshayajain.moneymanager.config.TimeConfig.ZONE)
    @SchedulerLock(name = "clearImports")
    public void clearOld() {
        LocalDateTime before = LocalDateTime.now(clock).minusDays(KEEP_DAYS);
        // the file's fingerprint stays, so that an imported file is still refused
        jdbc.update("DELETE FROM import_rows WHERE batch_id IN (SELECT id FROM import_batches WHERE created_at < ?)", before);
        jdbc.update("DELETE FROM import_batches WHERE status = 'OPEN' AND created_at < ?", before);
    }

    private Batch mine(long id, ProfileEntity me) {
        return jdbc.query("""
                        SELECT b.id, b.account_id, b.status FROM import_batches b JOIN accounts a ON a.id = b.account_id
                        WHERE b.id = ? AND a.profile_id = ?""",
                        (row, i) -> new Batch(row.getLong(1), row.getLong(2), "OPEN".equals(row.getString(3))),
                        id, me.getId())
                .stream().findFirst().orElseThrow(() -> new ResourceNotFoundException("Import", id));
    }

    // what the entry did to this account
    private static BigDecimal signed(TransactionDTO t, long accountId) {
        if (t.accountId() != accountId) {
            return t.amount();
        }
        return t.type() == TransactionType.INCOME ? t.amount() : t.amount().negate();
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
