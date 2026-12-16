package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.config.PayIn4Properties;
import com.jasonwj.snailpay.models.AccountSnapshot;
import com.jasonwj.snailpay.models.CustomerFacts;
import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.UUID;

/** The read-only SQL behind eligibility and decisions, plus the per-customer limit lock. */
@Component
@RequiredArgsConstructor
public class LoanAccountQueries {

    private final DatabaseClient databaseClient;
    private final PayIn4Properties properties;

    public Mono<CustomerFacts> customerFacts(UUID customerId) {
        return databaseClient.sql("""
                        SELECT c.status, c.kyc_status,
                               (c.email_verified_at IS NOT NULL) AS email_ok,
                               (c.phone_verified_at IS NOT NULL) AS phone_ok,
                               c.date_of_birth,
                               (SELECT a.state_province FROM customer_addresses a
                                 WHERE a.customer_id = c.id AND a.is_current
                                 ORDER BY a.created_at DESC LIMIT 1) AS state
                          FROM customers c WHERE c.id = :id
                        """)
                .bind("id", customerId)
                .map((row, meta) -> new CustomerFacts(
                        row.get("status", String.class),
                        row.get("kyc_status", String.class),
                        Boolean.TRUE.equals(row.get("email_ok", Boolean.class)),
                        Boolean.TRUE.equals(row.get("phone_ok", Boolean.class)),
                        row.get("date_of_birth", LocalDate.class),
                        row.get("state", String.class)))
                .one();
    }

    /** Reads the limit without locking (eligibility screen). A customer with no row gets the default. */
    public Mono<Long> limitOrDefault(UUID customerId) {
        return databaseClient.sql("SELECT limit_cents FROM customer_credit_limits WHERE customer_id = :id")
                .bind("id", customerId)
                .map((row, meta) -> row.get("limit_cents", Long.class))
                .one()
                .defaultIfEmpty(properties.defaultLimitCents());
    }

    /**
     * Creates the limit row if missing, then locks it until the surrounding transaction ends.
     * Two submissions by the same customer queue here, so they can't both spend the same limit.
     * Must be called inside a transaction.
     */
    public Mono<Long> lockLimit(UUID customerId) {
        return databaseClient.sql("""
                        INSERT INTO customer_credit_limits (customer_id, limit_cents)
                        VALUES (:id, :limit) ON CONFLICT (customer_id) DO NOTHING
                        """)
                .bind("id", customerId)
                .bind("limit", properties.defaultLimitCents())
                .then()
                .then(databaseClient.sql("SELECT limit_cents FROM customer_credit_limits WHERE customer_id = :id FOR UPDATE")
                        .bind("id", customerId)
                        .map((row, meta) -> row.get("limit_cents", Long.class))
                        .one());
    }

    public Mono<AccountSnapshot> snapshot(UUID customerId, long limitCents) {
        LocalDate today = LocalDate.now(properties.zone());
        return databaseClient.sql("""
                        SELECT
                          (SELECT COALESCE(SUM(i.amount_cents), 0) FROM loan_installments i
                             JOIN loan_plans p ON p.id = i.plan_id
                            WHERE p.customer_id = :c AND p.status = 'ACTIVE' AND i.status = 'SCHEDULED')::bigint AS scheduled,
                          (SELECT COALESCE(SUM(amount_cents), 0) FROM loan_requests
                            WHERE customer_id = :c AND status IN ('APPROVED', 'PENDING_REVIEW'))::bigint AS in_flight,
                          (SELECT COUNT(*) FROM loan_plans WHERE customer_id = :c AND status = 'ACTIVE')::int AS open_plans,
                          EXISTS (SELECT 1 FROM loan_installments i JOIN loan_plans p ON p.id = i.plan_id
                                   WHERE p.customer_id = :c AND i.status IN ('SCHEDULED', 'FAILED')
                                     AND i.due_date < :today) AS past_due,
                          (SELECT COUNT(*) FROM loan_requests
                            WHERE customer_id = :c AND created_at > now() - interval '24 hours')::int AS recent,
                          (SELECT COUNT(*) FROM loan_plans WHERE customer_id = :c AND status = 'PAID')::int AS completed
                        """)
                .bind("c", customerId)
                .bind("today", today)
                .map((row, meta) -> new AccountSnapshot(
                        limitCents,
                        row.get("scheduled", Long.class) + row.get("in_flight", Long.class),
                        row.get("open_plans", Integer.class),
                        Boolean.TRUE.equals(row.get("past_due", Boolean.class)),
                        row.get("recent", Integer.class),
                        row.get("completed", Integer.class)))
                .one();
    }
}
