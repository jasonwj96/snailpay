package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.InstallmentStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Table("loan_installments")
@Getter
@Setter
@NoArgsConstructor
public class LoanInstallment {

    @Id
    private UUID id;

    @Column("plan_id")
    private UUID planId;

    @Column("installment_number")
    private int number;

    @Column("due_date")
    private LocalDate dueDate;

    @Column("amount_cents")
    private long amountCents;

    private InstallmentStatus status = InstallmentStatus.SCHEDULED;

    @Column("paid_at")
    private Instant paidAt;
}
