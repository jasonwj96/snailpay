
package com.jasonwj.snailpay.models;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("password_reset_tokens")
public class PasswordResetToken {

    @Id
    @Column("id")
    public UUID id;

    @Column("customer_id")
    public UUID customerId;

    @Column("token_hash")
    public String tokenHash;

    @Column("created_at")
    public Instant createdAt;

    @Column("expires_at")
    public Instant expiresAt;

    @Column("used_at")
    public Instant usedAt;
}
