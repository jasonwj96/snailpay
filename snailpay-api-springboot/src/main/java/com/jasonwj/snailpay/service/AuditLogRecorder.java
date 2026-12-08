package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.enums.AuditEventType;
import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Appends rows to auth_audit_logs (append-only table). Plain SQL because
 * ip_address is INET and customer_id can be NULL (unknown email).
 */
@Component
@RequiredArgsConstructor
public class AuditLogRecorder {

    private static final Pattern IP_CHARS = Pattern.compile("^[0-9a-fA-F:.]{2,45}$");

    private final DatabaseClient databaseClient;

    public Mono<Void> record(UUID customerId, String emailAttempted, AuditEventType type,
                             String forwardedFor, String userAgent, String failureReason) {
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql("""
                        INSERT INTO auth_audit_logs
                            (customer_id, email_attempted, event_type, ip_address, user_agent, failure_reason)
                        VALUES
                            (:customerId, NULLIF(:email, ''), :type,
                             CAST(NULLIF(:ip, '') AS inet), NULLIF(:userAgent, ''), NULLIF(:reason, ''))
                        """)
                .bind("email", truncate(emailAttempted, 320))
                .bind("type", type.name())
                .bind("ip", sanitizeIp(forwardedFor))
                .bind("userAgent", truncate(userAgent, 512))
                .bind("reason", truncate(failureReason, 200));

        spec = customerId == null
                ? spec.bindNull("customerId", UUID.class)
                : spec.bind("customerId", customerId);

        return spec.then();
    }

    private static String sanitizeIp(String forwardedFor) {
        if (forwardedFor == null) {
            return "";
        }
        String first = forwardedFor.split(",")[0].trim();
        return IP_CHARS.matcher(first).matches() ? first : "";
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}