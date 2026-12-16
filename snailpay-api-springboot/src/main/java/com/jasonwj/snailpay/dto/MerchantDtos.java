package com.jasonwj.snailpay.dto;

import com.jasonwj.snailpay.enums.CheckoutStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Request and response shapes of the server-to-server merchant API. */
public final class MerchantDtos {

    private MerchantDtos() {
    }

    public record ItemDto(String name, int quantity, long unitPriceCents) {
    }

    public record CreateCheckoutRequest(
            String orderReference,
            long amountCents,
            String currency,
            String description,
            List<ItemDto> items,
            String successUrl,
            String cancelUrl
    ) {
    }

    public record CheckoutCreatedResponse(UUID checkoutId, String checkoutUrl, Instant expiresAt) {
    }

    /** What a store may rely on. Fulfil the order only when status is COMPLETED and loanStatus is ACCEPTED. */
    public record MerchantCheckoutStatus(
            UUID checkoutId,
            String orderReference,
            long amountCents,
            CheckoutStatus status,
            UUID loanRequestId,
            String loanStatus
    ) {
    }

    public record MerchantConfig(long minAmountCents, long maxAmountCents) {
    }
}
