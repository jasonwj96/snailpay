package com.jasonwj.snailpay.service;

import reactor.core.publisher.Mono;

import java.util.UUID;

/** True when the customer clears sanctions screening. The real implementation calls your screening vendor. */
public interface SanctionsScreening {

    Mono<Boolean> isClear(UUID customerId);
}
