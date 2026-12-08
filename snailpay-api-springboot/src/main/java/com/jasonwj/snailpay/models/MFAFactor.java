
package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.MFAFactorType;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("mfa_factors")
public class MFAFactor {

    @Id
    @Column("id")
    public UUID id;

    @Column("customer_id")
    public UUID customerId;

    @Column("type")
    public MFAFactorType type;

    @Column("secret_encrypted")
    public byte[] secretEncrypted;

    @Column("phone_number")
    public String phoneNumber;

    @Column("is_primary")
    public boolean isPrimary = false;

    @Column("verified_at")
    public Instant verifiedAt;

    @Column("created_at")
    public Instant createdAt;

    @Column("updated_at")
    public Instant updatedAt;
}
