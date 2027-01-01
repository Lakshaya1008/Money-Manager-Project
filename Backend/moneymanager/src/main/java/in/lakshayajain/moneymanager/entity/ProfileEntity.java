package in.lakshayajain.moneymanager.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "profile")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ProfileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Stops a save made from an older copy of the row, such as one that would undo a password reset. */
    @Version
    private Long version;

    private String fullName;

    @Column(unique = true)
    private String email;

    private String password;

    private String profileImageUrl;

    @Column(updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    private Boolean isActive;

    /** Raised on every password change; a token carrying an older number is refused. */
    @Builder.Default
    @Column(name = "token_version", nullable = false)
    private int tokenVersion = 0;

    @Column(name = "activation_token_expiry")
    private LocalDateTime activationTokenExpiry;

    @Builder.Default
    @Column(name = "emails_enabled", nullable = false)
    private boolean remindersEnabled = true;

    @Builder.Default
    @Column(name = "reports_enabled", nullable = false)
    private boolean reportsEnabled = true;

    /** False only for a new account that has not yet answered which emails it wants. */
    @Builder.Default
    @Column(name = "emails_asked", nullable = false)
    private boolean emailsAsked = true;

    /** Day of the month pay arrives, if told. */
    private Integer payday;

    private BigDecimal monthlySavingsTarget;

    @Column(name = "activation_token")
    private String activationToken;

    @Column(name = "reset_password_token")
    private String resetPasswordToken;

    @Column(name = "reset_password_token_expiry")
    private LocalDateTime resetPasswordTokenExpiry;

    @PrePersist
    public void prePersist() {
        if (this.isActive == null) {
            isActive = false;
        }
    }
}