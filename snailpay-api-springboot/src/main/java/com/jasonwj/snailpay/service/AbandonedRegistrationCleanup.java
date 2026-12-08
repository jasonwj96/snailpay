package com.jasonwj.snailpay.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Deletes registrations nobody finished, so the table doesn't fill with dead
 * PENDING customers that also block their email and phone from being reused.
 * Never touches a customer that has KYC data. Safe to run on several instances
 * at once (a second run just deletes nothing).
 */
@Slf4j
@Component
public class AbandonedRegistrationCleanup {

    private final DatabaseClient databaseClient;
    private final int abandonedAfterDays;

    public AbandonedRegistrationCleanup(DatabaseClient databaseClient,
                                        @Value("${snailpay.onboarding.abandoned-after-days:14}") int abandonedAfterDays) {
        this.databaseClient = databaseClient;
        this.abandonedAfterDays = abandonedAfterDays;
    }

    @Scheduled(cron = "0 30 3 * * *")
    public Mono<Void> deleteAbandonedRegistrations() {
        return databaseClient.sql("""
                        DELETE FROM customers c
                         WHERE c.status = 'PENDING'
                           AND c.kyc_status = 'NOT_STARTED'
                           AND c.created_at < now() - make_interval(days => :days)
                           AND NOT EXISTS (SELECT 1 FROM kyc_profiles k WHERE k.customer_id = c.id)
                           AND NOT EXISTS (SELECT 1 FROM kyc_documents d WHERE d.customer_id = c.id)
                        """)
                .bind("days", abandonedAfterDays)
                .fetch()
                .rowsUpdated()
                .doOnNext(count -> log.info("Deleted {} abandoned registrations", count))
                .onErrorResume(error -> {
                    log.error("Abandoned registration cleanup failed", error);
                    return Mono.empty();
                })
                .then();
    }
}