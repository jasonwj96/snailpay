package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.config.AuthProperties;
import com.jasonwj.snailpay.dto.LoginRequest;
import com.jasonwj.snailpay.dto.OnboardingStatusResponse;
import com.jasonwj.snailpay.enums.AuditEventType;
import com.jasonwj.snailpay.models.AuthCredential;
import com.jasonwj.snailpay.models.Customer;
import com.jasonwj.snailpay.repository.AuthCredentialRepository;
import com.jasonwj.snailpay.repository.CustomerRepository;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class AuthService {

    private record Account(Customer customer, AuthCredential credential) {
    }

    private final CustomerRepository customerRepository;
    private final AuthCredentialRepository credentialRepository;
    private final PasswordHasher passwordHasher;
    private final SessionService sessionService;
    private final OnboardingService onboardingService;
    private final AuditLogRecorder auditLogRecorder;
    private final AuthProperties properties;

    // Verified against when the email is unknown, so "no such account" takes
    // as long as "wrong password" and response time doesn't reveal which emails exist.
    private Mono<String> dummyHash;

    @PostConstruct
    void init() {
        dummyHash = passwordHasher.hash("snailpay-dummy-password-for-timing").cache();
    }

    // noRollbackFor: failed attempts (counter, lock, audit row) must be saved
    // even though the request ends in a 401.
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Mono<OnboardingStatusResponse> login(
            LoginRequest request,
            String forwardedFor,
            String userAgent,
            HttpServletResponse response
    ) {
        String email = request.email().trim();

        return customerRepository.findByEmailIgnoreCase(email)
                .flatMap(customer ->
                        credentialRepository.findByCustomerId(customer.getId())
                                .map(credential -> new Account(customer, credential))
                )
                .flatMap(account ->
                        attempt(account, request.password(), forwardedFor, userAgent, response)
                )
                .switchIfEmpty(Mono.defer(() ->
                        unknownAccount(email, request.password(), forwardedFor, userAgent)
                ));
    }

    private Mono<OnboardingStatusResponse> attempt(
            Account account,
            String password,
            String forwardedFor,
            String userAgent,
            HttpServletResponse response
    ) {
        Customer customer = account.customer();

        if (account.credential().isLocked()) {
            return auditLogRecorder
                    .record(
                            customer.getId(),
                            customer.getEmail(),
                            AuditEventType.LOGIN_FAILURE,
                            forwardedFor,
                            userAgent,
                            "ACCOUNT_LOCKED"
                    )
                    .then(Mono.error(invalidCredentials()));
        }

        return passwordHasher.matches(password, account.credential().getPasswordHash())
                .flatMap(matches -> matches
                        ? onSuccess(customer, forwardedFor, userAgent, response)
                        : onBadPassword(customer, forwardedFor, userAgent)
                );
    }

    private Mono<OnboardingStatusResponse> onSuccess(
            Customer customer,
            String forwardedFor,
            String userAgent,
            HttpServletResponse response
    ) {
        return credentialRepository.resetFailures(customer.getId())
                .then(sessionService.issueCookie(customer.getId(), userAgent, response))
                .then(auditLogRecorder.record(
                        customer.getId(),
                        customer.getEmail(),
                        AuditEventType.LOGIN_SUCCESS,
                        forwardedFor,
                        userAgent,
                        null
                ))
                .thenReturn(onboardingService.toStatus(customer));
    }

    private Mono<OnboardingStatusResponse> onBadPassword(
            Customer customer,
            String forwardedFor,
            String userAgent
    ) {
        return credentialRepository
                .registerFailure(
                        customer.getId(),
                        properties.maxFailedLogins(),
                        properties.lockMinutes()
                )
                .then(auditLogRecorder.record(
                        customer.getId(),
                        customer.getEmail(),
                        AuditEventType.LOGIN_FAILURE,
                        forwardedFor,
                        userAgent,
                        "BAD_PASSWORD"
                ))
                .then(credentialRepository.findByCustomerId(customer.getId()))
                .filter(AuthCredential::isLocked)
                .flatMap(locked ->
                        auditLogRecorder.record(
                                customer.getId(),
                                customer.getEmail(),
                                AuditEventType.ACCOUNT_LOCKED,
                                forwardedFor,
                                userAgent,
                                "TOO_MANY_ATTEMPTS"
                        )
                )
                .then(Mono.error(invalidCredentials()));
    }

    private Mono<OnboardingStatusResponse> unknownAccount(
            String email,
            String password,
            String forwardedFor,
            String userAgent
    ) {
        return dummyHash
                .flatMap(hash -> passwordHasher.matches(password, hash))
                .then(auditLogRecorder.record(
                        null,
                        email,
                        AuditEventType.LOGIN_FAILURE,
                        forwardedFor,
                        userAgent,
                        "UNKNOWN_EMAIL"
                ))
                .then(Mono.error(invalidCredentials()));
    }

    // Same message for every failure: unknown email, wrong password, locked account.
    private static ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid email or password"
        );
    }
}