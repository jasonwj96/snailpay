package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.LoanRequestStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Table("loan_requests")
@Getter
@Setter
@NoArgsConstructor
public class LoanRequest {

    @Id
    private UUID id;

    @Column("customer_id")
    private UUID customerId;

    @Column("checkout_session_id")
    private UUID checkoutSessionId;

    @Column("payment_method_id")
    private UUID paymentMethodId;

    @Column("amount_cents")
    private long amountCents;

    @Column("first_payment_cents")
    private long firstPaymentCents;

    // The day payment 1 is due. Stored so a request that finishes after midnight
    // still gets the schedule the customer agreed to.
    @Column("schedule_start_date")
    private LocalDate scheduleStartDate;

    private String description;

    private LoanRequestStatus status;

    @Column("idempotency_key")
    private String idempotencyKey;

    @Column("decided_at")
    private Instant decidedAt;

    @CreatedDate
    @Column("created_at")
    private Instant createdAt;

    @LastModifiedDate
    @Column("updated_at")
    private Instant updatedAt;
}
