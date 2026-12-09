package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.config.AuthProperties;
import com.jasonwj.snailpay.models.AuthSession;
import com.jasonwj.snailpay.repository.AuthSessionRepository;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Opaque server-side sessions. The browser holds a random 256-bit token in an
 * HttpOnly cookie (JavaScript can't read it, so an XSS bug can't steal it),
 * and the database holds only its SHA-256. Revoking a session is one UPDATE.
 */
@Service
@RequiredArgsConstructor
public class SessionService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthSessionRepository sessionRepository;
    private final AuthProperties properties;

    /** Creates a session row and sets the session cookie on the response. */
    public Mono<Void> issueCookie(
            UUID customerId,
            String userAgent,
            HttpServletResponse response
    ) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);

        AuthSession session = new AuthSession();
        session.setCustomerId(customerId);
        session.setTokenHash(hash(token));
        session.setUserAgent(truncate(userAgent));
        session.setExpiresAt(Instant.now().plus(properties.sessionTtl()));

        return sessionRepository.save(session)
                .doOnSuccess(saved ->
                        response.addHeader(
                                HttpHeaders.SET_COOKIE,
                                cookie(token, properties.sessionTtl()).toString()
                        )
                )
                .then();
    }

    /** Empty when the token is unknown, expired or revoked. */
    public Mono<UUID> resolveCustomerId(String token) {
        return sessionRepository.findByTokenHash(hash(token))
                .filter(session -> session.getRevokedAt() == null
                        && session.getExpiresAt().isAfter(Instant.now()))
                .map(AuthSession::getCustomerId);
    }

    public Mono<Void> revoke(String token) {
        return sessionRepository.revokeByTokenHash(hash(token)).then();
    }

    /** Clears the session cookie in the browser. */
    public void clearCookie(HttpServletResponse response) {
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                cookie("", Duration.ZERO).toString()
        );
    }

    public Optional<String> extractToken(HttpHeaders headers) {
        String prefix = properties.cookieName() + "=";

        for (String header : headers.getOrEmpty(HttpHeaders.COOKIE)) {
            for (String part : header.split(";")) {
                String candidate = part.trim();

                if (candidate.startsWith(prefix)
                        && candidate.length() > prefix.length()) {
                    return Optional.of(candidate.substring(prefix.length()));
                }
            }
        }

        return Optional.empty();
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(properties.cookieName(), value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(digest);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }

        return value.length() > 512
                ? value.substring(0, 512)
                : value;
    }
}