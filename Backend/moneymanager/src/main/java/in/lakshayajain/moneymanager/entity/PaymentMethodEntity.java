package in.lakshayajain.moneymanager.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/** A debit card or UPI ID that spends from an account. Only the last 4 digits of a number are ever kept. */
@Entity
@Table(name = "payment_methods")
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PaymentMethodEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", nullable = false)
    private AccountEntity account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentMethodType type;

    @Column(nullable = false)
    private String label;

    private String last4;

    private UUID requestKey;
}
