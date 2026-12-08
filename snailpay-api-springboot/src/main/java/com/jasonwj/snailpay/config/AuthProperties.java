package com.jasonwj.snailpay.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "snailpay.auth")
public record AuthProperties(
        Duration sessionTtl,
        String cookieName,
        Boolean cookieSecure,
        Integer maxFailedLogins,
        Integer lockMinutes
) {
    public AuthProperties {
        if (sessionTtl == null) {
            sessionTtl = Duration.ofDays(7);
        }
        if (cookieName == null || cookieName.isBlank()) {
            cookieName = "snailpay_session";
        }
        if (cookieSecure == null) {
            cookieSecure = true;
        }
        if (maxFailedLogins == null) {
            maxFailedLogins = 5;
        }
        if (lockMinutes == null) {
            lockMinutes = 15;
        }
    }
}