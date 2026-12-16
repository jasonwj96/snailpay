package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.enums.ChargeStatus;
import com.jasonwj.snailpay.models.LoanRequest;
import com.jasonwj.snailpay.repository.LoanRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;

/**
 * Settles requests stuck in APPROVED: the first payment was sent but we never got a clear answer
 * (timeout, crash between charge and save). Asks the processor what happened to the charge key.
 * Needs @EnableScheduling, which your AuthConfig already has.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentReconciliationJob {

    private static final Duration WAIT_BEFORE_CHECKING = Duration.ofSeconds(30);
    // The processor never heard of the charge and it has been this long: it was never sent, so fail it.
    private static final Duration GIVE_UP_AFTER = Duration.ofMinutes(2);

    private final LoanRequestRepository loanRequestRepository;
    private final PaymentProcessor paymentProcessor;
    private final PayIn4Service payIn4Service;

    @Scheduled(fixedDelay = 15_000, initialDelay = 20_000)
    public Mono<Void> run() {
        return loanRequestRepository.findStuckApproved(Instant.now().minus(WAIT_BEFORE_CHECKING))
                .concatMap(request -> settle(request)
                        .onErrorResume(e -> {
                            log.error("Reconciliation of request {} failed", request.getId(), e);
                            return Mono.empty();
                        }))
                .then();
    }

    private Mono<Void> settle(LoanRequest request) {
        return paymentProcessor.lookup(request.getId().toString()).flatMap(result -> {
            if (result.status() == ChargeStatus.NOT_FOUND
                    && request.getCreatedAt() != null
                    && request.getCreatedAt().isAfter(Instant.now().minus(GIVE_UP_AFTER))) {
                return Mono.empty(); // too early to say it was never sent
            }
            if (result.status() == ChargeStatus.NOT_FOUND) {
                return payIn4Service.finalizeFailed(request.getId());
            }
            return payIn4Service.applyChargeResult(request.getId(), result);
        });
    }
}
