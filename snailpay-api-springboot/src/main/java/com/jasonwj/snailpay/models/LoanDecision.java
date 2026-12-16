package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.DecisionOutcome;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("loan_decisions")
@Getter
@Setter
@NoArgsConstructor
public class LoanDecision {

    @Id
    private UUID id;

    @Column("loan_request_id")
    private UUID loanRequestId;

    private DecisionOutcome outcome;

    @Column("rule_set_version")
    private String ruleSetVersion;

    // Comma-separated codes from the approved list.
    @Column("reason_codes")
    private String reasonCodes;

    // JSON snapshot of the values the rules saw.
    private String inputs;

    @CreatedDate
    @Column("created_at")
    private Instant createdAt;
}
