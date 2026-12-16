package com.jasonwj.snailpay.controller;

import com.jasonwj.snailpay.dto.PayIn4Dtos.ResultResponse;
import com.jasonwj.snailpay.dto.PayIn4Dtos.ScreenResponse;
import com.jasonwj.snailpay.dto.PayIn4Dtos.SubmitRequest;
import com.jasonwj.snailpay.models.CurrentCustomerProvider;
import com.jasonwj.snailpay.service.PayIn4Service;
import lombok.RequiredArgsConstructor;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * The shopper-facing checkout. The customer always comes from the session cookie.
 * Business answers (declined, review, failed payment...) are HTTP 200 with an outcome; 4xx is for real errors.
 */
@RestController
@RequestMapping("/pay-in-4")
@RequiredArgsConstructor
public class PayIn4Controller {

    private final CurrentCustomerProvider currentCustomer;
    private final PayIn4Service payIn4Service;

    @GetMapping("/checkouts/{token}")
    public Mono<ScreenResponse> screen(ServerHttpRequest http, @PathVariable String token) {
        return currentCustomer.currentCustomerId(http.getHeaders())
                .flatMap(customerId -> payIn4Service.screen(customerId, token));
    }

    @PostMapping("/requests")
    public Mono<ResultResponse> submit(ServerHttpRequest http, @RequestBody SubmitRequest body) {
        return currentCustomer.currentCustomerId(http.getHeaders())
                .flatMap(customerId -> payIn4Service.submit(customerId, body,
                        http.getHeaders().getFirst("X-Forwarded-For"),
                        http.getHeaders().getFirst("User-Agent")));
    }

    // Polled while a request is PROCESSING.
    @GetMapping("/requests/{id}")
    public Mono<ResultResponse> status(ServerHttpRequest http, @PathVariable UUID id) {
        return currentCustomer.currentCustomerId(http.getHeaders())
                .flatMap(customerId -> payIn4Service.status(customerId, id));
    }
}
