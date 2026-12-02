package com.indiedev.backend.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "account_restorations")
public class AccountRestoration {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long administratorId;
    @Enumerated(EnumType.STRING)
    private AccountStatus previousStatus;
    @Column(length = 500)
    private String reason;
    private Instant restoredAt;

    protected AccountRestoration() {}

    public AccountRestoration(Long accountId, Long administratorId, AccountStatus previousStatus, String reason) {
        this.accountId = accountId;
        this.administratorId = administratorId;
        this.previousStatus = previousStatus;
        this.reason = reason;
        this.restoredAt = Instant.now();
    }
}
