package in.lakshayajain.moneymanager.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Formula;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "transactions")
@Getter
@Setter
@NoArgsConstructor
public class TransactionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    private ProfileEntity profile;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    @Column(nullable = false)
    private String name;

    private String icon;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private CategoryEntity category;

    @Column(nullable = false)
    private LocalDateTime date;

    private UUID requestKey;

    /** The bank's number for the payment, if the entry came from a message or a statement. */
    @Column(updatable = false)
    private String referenceNo;

    /** The debit card or UPI ID used, if one was picked. */
    private Long paymentMethodId;

    /** Set when a standing instruction added it, with the date that instruction was for. */
    @Column(updatable = false)
    private Long recurringId;

    @Column(updatable = false)
    private LocalDate dueDate;

    @Column(updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "transaction", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("amount") // money out comes first
    @BatchSize(size = 200) // no query per row
    private List<EntryEntity> entries = new ArrayList<>();

    /** The amount as shown, for sorting a search by it. */
    @Formula("(select case when type = 'EXPENSE' then -min(x.amount) else max(x.amount) end "
            + "from account_entries x where x.transaction_id = id)")
    private BigDecimal shownAmount;

    /** Replaces the entries: money out of or into one account, or from one to another. */
    public void post(AccountEntity from, AccountEntity to, BigDecimal amount) {
        entries.clear();
        entries.add(new EntryEntity(this, from, type == TransactionType.INCOME ? amount : amount.negate()));
        if (type == TransactionType.TRANSFER) {
            entries.add(new EntryEntity(this, to, amount));
        }
    }

    public BigDecimal amount() {
        // an old negative row keeps its sign
        BigDecimal first = entries.getFirst().getAmount();
        return type == TransactionType.INCOME ? first : first.negate();
    }

    public AccountEntity from() {
        return entries.getFirst().getAccount();
    }

    public AccountEntity to() {
        return type == TransactionType.TRANSFER ? entries.getLast().getAccount() : null;
    }
}
