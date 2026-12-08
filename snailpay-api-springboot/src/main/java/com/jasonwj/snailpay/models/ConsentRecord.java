
package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.ConsentType;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("consent_records")
public class ConsentRecord {

    @Id
    @Column("id")
    public UUID id;

    @Column("customer_id")
    public UUID customerId;

    @Column("consent_type")
    public ConsentType consentType;

    @Column("document_version")
    public String documentVersion;

    @Column("accepted_at")
    public Instant acceptedAt;

    // PostgreSQL INET stored as a String.
    @Column("ip_address")
    public String ipAddress;

    @Column("user_agent")
    public String userAgent;

    @Column("created_at")
    public Instant createdAt;
}
