package com.jasonwj.snailpay.dto;

import com.jasonwj.snailpay.dto.MerchantDtos.ItemDto;
import com.jasonwj.snailpay.enums.ResultOutcome;
import com.jasonwj.snailpay.models.EligibilityResult;
import com.jasonwj.snailpay.models.ScheduledInstallment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Request and response shapes of the customer-facing checkout screen. */
public final class PayIn4Dtos {

    private PayIn4Dtos() {
    }

    public record CheckoutView(
            UUID checkoutId,
            String merchantName,
            String description,
            long amountCents,
            String currency,
            List<ItemDto> items,
            Instant expiresAt
    ) {
    }

    /** version changes whenever dates or amounts change; the client sends it back so a stale review is caught. */
    public record ScheduleView(String version, List<ScheduledInstallment> installments) {
    }

    public record PaymentMethodView(UUID id, String brand, String last4, int expMonth, int expYear, boolean defaultMethod) {
    }

    public record TermsView(String planTermsVersion, String paymentAuthorizationVersion, String lenderName) {
    }

    public record ScreenResponse(
            CheckoutView checkout,
            EligibilityResult eligibility,
            ScheduleView schedule,
            List<PaymentMethodView> paymentMethods,
            TermsView terms,
            ResultResponse existingResult
    ) {
    }

    public record SubmitRequest(
            String token,
            UUID paymentMethodId,
            String scheduleVersion,
            boolean acceptPlanTerms,
            boolean authorizeRecurringPayments,
            String idempotencyKey
    ) {
    }

    /** returnUrl is set only when the shopper should go back to the store (accepted, or finished without a plan). */
    public record ResultResponse(
            ResultOutcome outcome,
            UUID requestId,
            String message,
            List<String> reasons,
            ScheduleView schedule,
            boolean retryable,
            String returnUrl
    ) {
    }
}
