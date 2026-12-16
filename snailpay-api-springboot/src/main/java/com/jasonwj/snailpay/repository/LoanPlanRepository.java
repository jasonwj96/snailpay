package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.LoanPlan;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface LoanPlanRepository extends ReactiveCrudRepository<LoanPlan, UUID> {

    Mono<LoanPlan> findByLoanRequestId(UUID loanRequestId);
}
