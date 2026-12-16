package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.util.Hashing;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

/** DEV ONLY: makes sure the demo store exists, so the fake store works right after startup. */
@Slf4j
@Component
@Profile("dev")
@RequiredArgsConstructor
public class DevMerchantSeeder implements ApplicationRunner {

    private final DatabaseClient databaseClient;

    @Value("${snailpay.dev.merchant-api-key:sk_test_snail_shoes_demo}")
    private String apiKey;

    @Value("${snailpay.dev.merchant-origin:http://localhost:4300}")
    private String origin;

    @Override
    public void run(ApplicationArguments args) {
        databaseClient.sql("""
                        INSERT INTO merchants (name, api_key_hash, redirect_origin)
                        VALUES (:name, :hash, :origin)
                        ON CONFLICT (api_key_hash)
                        DO UPDATE SET name = EXCLUDED.name, redirect_origin = EXCLUDED.redirect_origin, status = 'ACTIVE'
                        """)
                .bind("name", "Snail Shoes (demo store)")
                .bind("hash", Hashing.sha256Hex(apiKey))
                .bind("origin", origin)
                .then()
                .block();
        log.info("Dev merchant ready: Snail Shoes, origin {}", origin);
    }
}
