package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.LoanRequest;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface LoanRequestRepository extends ReactiveCrudRepository<LoanRequest, UUID> {

    Mono<LoanRequest> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

    Mono<LoanRequest> findByIdAndCustomerId(UUID id, UUID customerId);

    @Query("SELECT * FROM loan_requests WHERE checkout_session_id = :checkoutId ORDER BY created_at DESC LIMIT 1")
    Mono<LoanRequest> findLatestByCheckoutSessionId(@Param("checkoutId") UUID checkoutId);

    // Approved but the first payment never got a clear answer.
    @Query("SELECT * FROM loan_requests WHERE status = 'APPROVED' AND created_at < :before ORDER BY created_at LIMIT 50")
    Flux<LoanRequest> findStuckApproved(@Param("before") Instant before);

    // Compare-and-set: returns 1 only for the caller that actually made the change,
    // so the request thread and the reconciliation job can't both finalize it.
    @Modifying
    @Query("UPDATE loan_requests SET status = :toStatus, decided_at = now(), updated_at = now() WHERE id = :id AND status = :fromStatus")
    Mono<Integer> transition(@Param("id") UUID id, @Param("fromStatus") String fromStatus, @Param("toStatus") String toStatus);
}
