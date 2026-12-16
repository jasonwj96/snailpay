package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.LoanDecision;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface LoanDecisionRepository extends ReactiveCrudRepository<LoanDecision, UUID> {

    @Query("SELECT * FROM loan_decisions WHERE loan_request_id = :requestId ORDER BY created_at DESC LIMIT 1")
    Mono<LoanDecision> findLatestByLoanRequestId(@Param("requestId") UUID requestId);
}
