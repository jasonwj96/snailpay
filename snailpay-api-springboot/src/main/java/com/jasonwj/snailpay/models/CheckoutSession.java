package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.CheckoutStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("checkout_sessions")
@Getter
@Setter
@NoArgsConstructor
public class CheckoutSession {

    @Id
    private UUID id;

    @Column("merchant_id")
    private UUID merchantId;

    @Column("token_hash")
    private String tokenHash;

    @Column("order_reference")
    private String orderReference;

    @Column("amount_cents")
    private long amountCents;

    private String currency = "USD";

    private String description;

    // JSON array text, written and read by CheckoutService.
    private String items;

    @Column("success_url")
    private String successUrl;

    @Column("cancel_url")
    private String cancelUrl;

    private CheckoutStatus status = CheckoutStatus.OPEN;

    @Column("customer_id")
    private UUID customerId;

    @CreatedDate
    @Column("created_at")
    private Instant createdAt;

    @Column("expires_at")
    private Instant expiresAt;

    @Column("completed_at")
    private Instant completedAt;
}
