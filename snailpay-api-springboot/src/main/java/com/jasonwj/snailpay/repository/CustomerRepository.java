package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.Customer;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface CustomerRepository extends ReactiveCrudRepository<Customer, UUID> {

    Mono<Customer> findByExternalId(String externalId);

    @Query("SELECT * FROM customers WHERE lower(email) = lower(:email)")
    Mono<Customer> findByEmailIgnoreCase(@Param("email") String email);
}