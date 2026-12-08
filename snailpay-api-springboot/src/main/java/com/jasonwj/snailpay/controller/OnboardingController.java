package com.jasonwj.snailpay.controller;

import com.jasonwj.snailpay.dto.OnboardingStatusResponse;
import com.jasonwj.snailpay.models.CurrentCustomerProvider;
import com.jasonwj.snailpay.service.OnboardingService;
import com.jasonwj.snailpay.service.SessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/onboarding")
@RequiredArgsConstructor
public class OnboardingController {

    private final CurrentCustomerProvider currentCustomer;
    private final OnboardingService onboardingService;
    private final SessionService sessionService;

    // Where did this customer leave off? 401 when there is no valid session.
    @GetMapping("/status")
    public Mono<OnboardingStatusResponse> status(ServerHttpRequest http) {
        return currentCustomer.currentCustomerId(http.getHeaders())
                .flatMap(onboardingService::status);
    }

    // Delete my unfinished registration (409 once identity data exists).
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> cancel(ServerHttpRequest http, ServerHttpResponse response) {
        HttpHeaders headers = http.getHeaders();
        return currentCustomer.currentCustomerId(headers)
                .flatMap(onboardingService::cancelRegistration)
                .doOnSuccess(done -> sessionService.clearCookie(response));
    }
}