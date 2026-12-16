package com.jasonwj.snailpay.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

/**
 * snailpay.pay-in-4.* — every number the rules use lives here, so changing a limit
 * is a config change, not a code change. Money is in cents.
 */
@ConfigurationProperties(prefix = "snailpay.pay-in-4")
public record PayIn4Properties(
        @DefaultValue("5000") long minAmountCents,
        @DefaultValue("100000") long maxAmountCents,
        // Starting limit for a customer with no row yet. Dev default $1,000; the requirements doc proposes $200 for production.
        @DefaultValue("100000") long defaultLimitCents,
        @DefaultValue("3") int maxOpenPlans,
        @DefaultValue("3") int maxRequestsPer24h,
        // A customer's first plan above this goes to manual review.
        @DefaultValue("50000") long reviewThresholdCents,
        @DefaultValue("30m") Duration checkoutTtl,
        @DefaultValue("2026-12-v1") String ruleSetVersion,
        @DefaultValue("2026-12-v1") String planTermsVersion,
        @DefaultValue("2026-12-v1") String paymentAuthorizationVersion,
        // PLACEHOLDER: replace with the licensed lender's legal name once counsel confirms it.
        @DefaultValue("Snailpay Lending, LLC [placeholder]") String lenderName,
        @DefaultValue("America/New_York") ZoneId zone,
        // Two-letter state codes where Pay in 4 is not offered (counsel decides the list).
        @DefaultValue List<String> unsupportedStates
) {
}
