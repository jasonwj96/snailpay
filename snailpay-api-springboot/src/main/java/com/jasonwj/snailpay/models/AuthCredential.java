package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.PasswordAlgo;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("auth_credentials")
@Getter
@Setter
@NoArgsConstructor
public class AuthCredential {

    @Id
    private UUID id;

    @Column("customer_id")
    private UUID customerId;

    @Column("password_hash")
    private String passwordHash;

    @Column("password_algo")
    private PasswordAlgo passwordAlgo = PasswordAlgo.ARGON2ID;

    @Column("password_updated_at")
    private Instant passwordUpdatedAt = Instant.now();

    @Column("failed_login_attempts")
    private int failedLoginAttempts = 0;

    @Column("locked_until")
    private Instant lockedUntil;

    @CreatedDate
    @Column("created_at")
    private Instant createdAt;

    @LastModifiedDate
    @Column("updated_at")
    private Instant updatedAt;

    public boolean isLocked() {
        return lockedUntil != null && lockedUntil.isAfter(Instant.now());
    }
}