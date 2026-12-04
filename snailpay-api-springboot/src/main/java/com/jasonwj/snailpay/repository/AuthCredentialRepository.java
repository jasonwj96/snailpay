package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.AuthCredential;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface AuthCredentialRepository extends ReactiveCrudRepository<AuthCredential, UUID> {

    Mono<AuthCredential> findByCustomerId(UUID customerId);
}