
package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.AuditEventType;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("auth_audit_logs")
public class AuthAuditLog {

    @Id
    @Column("id")
    public UUID id;

    // Nullable: failed attempts against unknown emails
    // have no customer to link.
    @Column("customer_id")
    public UUID customerId;

    @Column("email_attempted")
    public String emailAttempted;

    @Column("event_type")
    public AuditEventType eventType;

    @Column("ip_address")
    public String ipAddress;

    @Column("user_agent")
    public String userAgent;

    @Column("failure_reason")
    public String failureReason;

    @Column("created_at")
    public Instant createdAt;
}
