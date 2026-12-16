package com.jasonwj.snailpay.service;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.UUID;

/** DEV ONLY: everybody clears. There is deliberately no bean outside the dev profile, so the app won't start in prod until a real screening is wired in. */
@Component
@Profile("dev")
public class DevSanctionsScreening implements SanctionsScreening {

    @Override
    public Mono<Boolean> isClear(UUID customerId) {
        return Mono.just(true);
    }
}
