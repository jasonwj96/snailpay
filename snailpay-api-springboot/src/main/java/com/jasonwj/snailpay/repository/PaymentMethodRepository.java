package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.PaymentMethod;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface PaymentMethodRepository extends ReactiveCrudRepository<PaymentMethod, UUID> {

    @Query("SELECT * FROM payment_methods WHERE customer_id = :customerId AND status = 'ACTIVE' ORDER BY is_default DESC, created_at")
    Flux<PaymentMethod> findActiveByCustomerId(@Param("customerId") UUID customerId);

    @Query("SELECT * FROM payment_methods WHERE id = :id AND customer_id = :customerId AND status = 'ACTIVE'")
    Mono<PaymentMethod> findActiveByIdAndCustomerId(@Param("id") UUID id, @Param("customerId") UUID customerId);
}
