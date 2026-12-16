package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.PlanStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("loan_plans")
@Getter
@Setter
@NoArgsConstructor
public class LoanPlan {

    @Id
    private UUID id;

    @Column("loan_request_id")
    private UUID loanRequestId;

    @Column("customer_id")
    private UUID customerId;

    @Column("total_cents")
    private long totalCents;

    private PlanStatus status = PlanStatus.ACTIVE;

    @CreatedDate
    @Column("created_at")
    private Instant createdAt;
}
