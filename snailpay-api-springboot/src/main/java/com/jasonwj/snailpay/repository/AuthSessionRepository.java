package com.jasonwj.snailpay.repository;

import com.jasonwj.snailpay.models.AuthSession;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface AuthSessionRepository extends ReactiveCrudRepository<AuthSession, UUID> {

    Mono<AuthSession> findByTokenHash(String tokenHash);

    @Modifying
    @Query("UPDATE auth_sessions SET revoked_at = now() WHERE token_hash = :tokenHash AND revoked_at IS NULL")
    Mono<Integer> revokeByTokenHash(@Param("tokenHash") String tokenHash);
}