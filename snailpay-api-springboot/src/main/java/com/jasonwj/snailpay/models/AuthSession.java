
package com.jasonwj.snailpay.models;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Table("auth_sessions")
public class AuthSession {

    @Id
    private UUID id;

    @Column("customer_id")
    private UUID customerId;

    @Column("token_hash")
    private String tokenHash;

    @Column("device_info")
    private String deviceInfo;

    @Column("ip_address")
    private String ipAddress;

    @Column("user_agent")
    private String userAgent;

    @Column("created_at")
    private Instant createdAt;

    @Column("expires_at")
    private Instant expiresAt;

    @Column("revoked_at")
    private Instant revokedAt;
}
