package in.lakshayajain.moneymanager.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "accounts")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AccountEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    private ProfileEntity profile;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;

    private String last4;

    @Builder.Default
    @Column(nullable = false)
    private BigDecimal openingBalance = BigDecimal.ZERO;

    private BigDecimal creditLimit;

    private UUID requestKey;

    private boolean isDefault;

    private boolean isArchived;

    @Builder.Default
    private boolean inSafeToSpend = true;

    // cards only
    private Integer statementDay;

    private Integer dueDay;

    private BigDecimal minimumDue;

    private LocalDate minimumDueOn;

    private LocalDate remindedFor;

    /** People only. */
    private LocalDate dueDate;

    /** The columns picked for this account's last bank statement. */
    private String importColumns;
}
