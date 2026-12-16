package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.enums.ChargeStatus;
import com.jasonwj.snailpay.models.ChargeCommand;
import com.jasonwj.snailpay.models.ChargeResult;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DEV ONLY. Test cards, decided by the token's last four digits:
 *   4242  succeeds
 *   0002  is declined
 *   0341  succeeds at the processor but the answer is "lost" (timeout), so the request
 *         stays PROCESSING until the reconciliation job looks the charge up
 * The ledger is in memory: a restart forgets it.
 */
@Component
@Profile("dev")
public class FakePaymentProcessor implements PaymentProcessor {

    private final Map<String, ChargeResult> ledger = new ConcurrentHashMap<>();

    @Override
    public Mono<ChargeResult> charge(ChargeCommand command) {
        String token = command.processorToken();
        ChargeResult recorded = ledger.computeIfAbsent(command.chargeKey(), key -> {
            if (token.endsWith("0002")) {
                return new ChargeResult(ChargeStatus.DECLINED, null);
            }
            return new ChargeResult(ChargeStatus.SUCCEEDED, "ch_test_" + key);
        });
        if (token.endsWith("0341") && recorded.status() == ChargeStatus.SUCCEEDED) {
            return Mono.just(ChargeResult.unknown()).delayElement(Duration.ofMillis(800));
        }
        return Mono.just(recorded).delayElement(Duration.ofMillis(600));
    }

    @Override
    public Mono<ChargeResult> lookup(String chargeKey) {
        return Mono.just(ledger.getOrDefault(chargeKey, new ChargeResult(ChargeStatus.NOT_FOUND, null)));
    }
}
