package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.dto.OnboardingStatusResponse;
import com.jasonwj.snailpay.enums.CustomerStatus;
import com.jasonwj.snailpay.enums.KycStatus;
import com.jasonwj.snailpay.enums.OnboardingStep;
import com.jasonwj.snailpay.models.Customer;
import com.jasonwj.snailpay.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OnboardingService {

    private final CustomerRepository customerRepository;
    private final DatabaseClient databaseClient;

    public Mono<OnboardingStatusResponse> status(UUID customerId) {
        return customerRepository.findById(customerId).map(this::toStatus);
    }

    public OnboardingStatusResponse toStatus(Customer customer) {
        boolean emailVerified = customer.getEmailVerifiedAt() != null;
        boolean phoneVerified = customer.getPhoneVerifiedAt() != null;

        OnboardingStep next;
        if (!emailVerified) {
            next = OnboardingStep.VERIFY_EMAIL;
        } else if (!phoneVerified) {
            next = OnboardingStep.VERIFY_PHONE;
        } else if (customer.getKycStatus() == KycStatus.NOT_STARTED) {
            next = OnboardingStep.KYC;
        } else {
            next = OnboardingStep.COMPLETE;
        }

        return new OnboardingStatusResponse(
                customer.getExternalId(), customer.getEmail(), customer.getStatus(), customer.getKycStatus(),
                customer.getCreatedAt(), customer.getUpdatedAt(), emailVerified, phoneVerified, next);
    }

    /**
     * Lets a customer delete their own unfinished registration. Child rows
     * (credentials, sessions, tokens, consents, codes) go with the customer through
     * ON DELETE CASCADE. It is refused once any identity data exists: KYC records
     * and the S3 documents behind them are subject to retention rules and need a
     * support process, not a self-service delete.
     */
    @Transactional
    public Mono<Void> cancelRegistration(UUID customerId) {
        return customerRepository.findById(customerId)
                .flatMap(customer -> {
                    if (customer.getStatus() != CustomerStatus.PENDING) {
                        return conflict("Only an unfinished registration can be deleted.");
                    }
                    return hasKycData(customerId).flatMap(hasData -> hasData
                            ? conflict("This registration already contains identity information. Please contact support.")
                            : customerRepository.deleteById(customerId));
                });
    }

    private Mono<Boolean> hasKycData(UUID customerId) {
        return databaseClient.sql("""
                        SELECT (EXISTS (SELECT 1 FROM kyc_profiles WHERE customer_id = :id)
                             OR EXISTS (SELECT 1 FROM kyc_documents WHERE customer_id = :id)) AS has_data
                        """)
                .bind("id", customerId)
                .map(row -> Boolean.TRUE.equals(row.get("has_data", Boolean.class)))
                .one();
    }

    private static Mono<Void> conflict(String message) {
        return Mono.error(new ResponseStatusException(HttpStatus.CONFLICT, message));
    }
}