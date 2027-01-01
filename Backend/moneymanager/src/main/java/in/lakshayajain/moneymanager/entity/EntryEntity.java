package in.lakshayajain.moneymanager.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** What one transaction did to one account: plus is money in, minus money out. */
@Entity
@Table(name = "account_entries")
@Getter
@NoArgsConstructor
public class EntryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_id", nullable = false)
    private TransactionEntity transaction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", nullable = false)
    private AccountEntity account;

    @Column(nullable = false)
    private BigDecimal amount;

    EntryEntity(TransactionEntity transaction, AccountEntity account, BigDecimal amount) {
        this.transaction = transaction;
        this.account = account;
        this.amount = amount;
    }
}
