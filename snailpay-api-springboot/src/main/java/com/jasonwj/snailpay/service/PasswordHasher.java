package com.jasonwj.snailpay.service;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Argon2id hashing. Parameters follow the OWASP minimum for Argon2id
 * (19 MiB memory, 2 iterations, 1 lane). They are embedded in each encoded
 * hash ($argon2id$v=19$m=19456,t=2,p=1$salt$hash), so they can be raised later
 * without breaking existing hashes. A random 16-byte salt is generated per hash.
 * <p>
 * Hashing is deliberately slow and memory-hungry, so it runs on boundedElastic
 * and never on an event-loop thread.
 */
@Component
public class PasswordHasher {

    private static final int SALT_LENGTH_BYTES = 16;
    private static final int HASH_LENGTH_BYTES = 32;
    private static final int PARALLELISM = 1;
    private static final int MEMORY_KIB = 19_456;
    private static final int ITERATIONS = 2;

    private final Argon2PasswordEncoder encoder = new Argon2PasswordEncoder(
            SALT_LENGTH_BYTES, HASH_LENGTH_BYTES, PARALLELISM, MEMORY_KIB, ITERATIONS);

    public Mono<String> hash(String rawPassword) {
        return Mono.fromCallable(() -> encoder.encode(rawPassword))
                .subscribeOn(Schedulers.boundedElastic());
    }

    public Mono<Boolean> matches(String rawPassword, String encodedHash) {
        return Mono.fromCallable(() -> encoder.matches(rawPassword, encodedHash))
                .subscribeOn(Schedulers.boundedElastic());
    }
}