package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.Merchant;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface MerchantRepository extends ReactiveCrudRepository<Merchant, UUID> {

    Mono<Merchant> findByApiKeyHash(String apiKeyHash);
}
