package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.dto.CustomerRegistrationRequest;
import com.jasonwj.snailpay.dto.CustomerRegistrationResponse;
import com.jasonwj.snailpay.mapper.CustomerMapper;
import com.jasonwj.snailpay.models.AuthCredential;
import com.jasonwj.snailpay.models.Customer;
import com.jasonwj.snailpay.repository.AuthCredentialRepository;
import com.jasonwj.snailpay.repository.CustomerRepository;
import com.jasonwj.snailpay.util.IdGenerator;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final AuthCredentialRepository credentialRepository;
    private final CustomerMapper customerMapper;
    private final IdGenerator idGenerator;
    private final PasswordHasher passwordHasher;

    // Customer and credential are saved in one transaction: a failure on either
    // (e.g. a duplicate email) rolls back both, so there is never a customer
    // without a password.
    @Transactional
    public Mono<CustomerRegistrationResponse> createCustomer(@Valid CustomerRegistrationRequest request) {
        Customer newCustomer = customerMapper.toEntity(request);
        newCustomer.setExternalId(idGenerator.getPublicCustomerId());

        return passwordHasher.hash(request.getPassword())
                .flatMap(hash -> customerRepository.save(newCustomer)
                        .flatMap(saved -> {
                            AuthCredential credential = new AuthCredential();
                            credential.setCustomerId(saved.getId());
                            credential.setPasswordHash(hash);
                            return credentialRepository.save(credential).thenReturn(saved);
                        }))
                .map(customerMapper::toResponse);
    }
}