package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.models.ChargeCommand;
import com.jasonwj.snailpay.models.ChargeResult;
import reactor.core.publisher.Mono;

public interface PaymentProcessor {

    /** Idempotent by chargeKey: calling twice with the same key never charges twice. */
    Mono<ChargeResult> charge(ChargeCommand command);

    /** What happened to this chargeKey? NOT_FOUND when the processor never saw it. */
    Mono<ChargeResult> lookup(String chargeKey);
}
