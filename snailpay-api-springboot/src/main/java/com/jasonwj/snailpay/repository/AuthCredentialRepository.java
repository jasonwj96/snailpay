package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.AuthCredential;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface AuthCredentialRepository extends ReactiveCrudRepository<AuthCredential, UUID> {

    Mono<AuthCredential> findByCustomerId(UUID customerId);

    @Modifying
    @Query("""
            UPDATE auth_credentials
               SET failed_login_attempts = CASE WHEN failed_login_attempts + 1 >= :maxAttempts
                                                THEN 0 ELSE failed_login_attempts + 1 END,
                   locked_until = CASE WHEN failed_login_attempts + 1 >= :maxAttempts
                                       THEN now() + (:lockMinutes * interval '1 minute')
                                       ELSE locked_until END,
                   updated_at = now()
             WHERE customer_id = :customerId
            """)
    Mono<Integer> registerFailure(@Param("customerId") UUID customerId,
                                  @Param("maxAttempts") int maxAttempts,
                                  @Param("lockMinutes") int lockMinutes);

    @Modifying
    @Query("""
            UPDATE auth_credentials
               SET failed_login_attempts = 0, locked_until = NULL, updated_at = now()
             WHERE customer_id = :customerId
            """)
    Mono<Integer> resetFailures(@Param("customerId") UUID customerId);
}