package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.CheckoutSession;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface CheckoutSessionRepository extends ReactiveCrudRepository<CheckoutSession, UUID> {

    Mono<CheckoutSession> findByTokenHash(String tokenHash);

    Mono<CheckoutSession> findByIdAndMerchantId(UUID id, UUID merchantId);

    // Ties the checkout to the first customer who submits and moves it out of OPEN
    // when the request ended there (DECLINED, PENDING_REVIEW). Only touches OPEN rows.
    @Modifying
    @Query("""
            UPDATE checkout_sessions
               SET customer_id = COALESCE(customer_id, :customerId), status = :status
             WHERE id = :id AND status = 'OPEN'
            """)
    Mono<Integer> bind(@Param("id") UUID id, @Param("customerId") UUID customerId, @Param("status") String status);

    // A review that ends in approval or decline moves the checkout on from PENDING_REVIEW too.
    @Modifying
    @Query("UPDATE checkout_sessions SET status = 'COMPLETED', completed_at = now() WHERE id = :id AND status IN ('OPEN', 'PENDING_REVIEW')")
    Mono<Integer> complete(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE checkout_sessions SET status = 'EXPIRED' WHERE id = :id AND status = 'OPEN'")
    Mono<Integer> expire(@Param("id") UUID id);
}
