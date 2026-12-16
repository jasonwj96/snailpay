package com.jasonwj.snailpay.controller;

import com.jasonwj.snailpay.dto.PayIn4Dtos.PaymentMethodView;
import com.jasonwj.snailpay.models.CurrentCustomerProvider;
import com.jasonwj.snailpay.service.PaymentMethodService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * DEV ONLY. These shortcuts skip real identity verification and card tokenization, so they must
 * never exist outside the dev profile. @Profile("dev") keeps the whole controller out of other profiles.
 */
@RestController
@Profile("dev")
@RequestMapping("/dev")
@RequiredArgsConstructor
public class DevController {

    private final CurrentCustomerProvider currentCustomer;
    private final DatabaseClient databaseClient;
    private final PaymentMethodService paymentMethodService;

    // Nothing else sets ACTIVE / VERIFIED yet, so this stands in for the real approval.
    @PostMapping("/customers/me/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> approve(ServerHttpRequest http) {
        return currentCustomer.currentCustomerId(http.getHeaders())
                .flatMap(id -> databaseClient.sql("""
                                UPDATE customers
                                   SET status = 'ACTIVE', kyc_status = 'VERIFIED',
                                       kyc_verified_at = COALESCE(kyc_verified_at, now()),
                                       email_verified_at = COALESCE(email_verified_at, now()),
                                       phone_verified_at = COALESCE(phone_verified_at, now()),
                                       updated_at = now()
                                 WHERE id = :id
                                """)
                        .bind("id", id)
                        .then());
    }

    @PostMapping("/payment-methods/test-cards")
    public Flux<PaymentMethodView> addTestCards(ServerHttpRequest http) {
        return currentCustomer.currentCustomerId(http.getHeaders())
                .flatMapMany(paymentMethodService::addTestCards)
                .map(m -> new PaymentMethodView(m.getId(), m.getBrand(), m.getLast4(), m.getExpMonth(),
                        m.getExpYear(), m.isDefaultMethod()));
    }
}
