package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.enums.CustomerStatus;
import com.jasonwj.snailpay.models.CurrentCustomerProvider;
import com.jasonwj.snailpay.models.Customer;
import com.jasonwj.snailpay.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Real implementation: the customer comes from the session cookie, so one
 * customer can never act on another's data. Replaces DevCurrentCustomerProvider
 * (delete that class and the X-Dev-External-Id interceptor in Angular).
 */
@Component
@RequiredArgsConstructor
public class SessionCurrentCustomerProvider implements CurrentCustomerProvider {

    private final SessionService sessionService;
    private final CustomerRepository customerRepository;

    @Override
    public Mono<UUID> currentCustomerId(HttpHeaders headers) {
        return Mono.justOrEmpty(sessionService.extractToken(headers))
                .flatMap(sessionService::resolveCustomerId)
                .flatMap(customerRepository::findById)
                // A suspended, locked or closed customer's old sessions stop working at once.
                .filter(customer -> customer.getStatus() == CustomerStatus.PENDING
                        || customer.getStatus() == CustomerStatus.ACTIVE)
                .map(Customer::getId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated")));
    }
}