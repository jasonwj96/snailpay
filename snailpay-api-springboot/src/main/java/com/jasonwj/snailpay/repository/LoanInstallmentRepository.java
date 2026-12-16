package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.LoanInstallment;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

import java.util.UUID;

@Repository
public interface LoanInstallmentRepository extends ReactiveCrudRepository<LoanInstallment, UUID> {

    @Query("SELECT * FROM loan_installments WHERE plan_id = :planId ORDER BY installment_number")
    Flux<LoanInstallment> findByPlanIdOrdered(@Param("planId") UUID planId);
}
