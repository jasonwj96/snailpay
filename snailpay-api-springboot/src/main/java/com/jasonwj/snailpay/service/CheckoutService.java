package com.jasonwj.snailpay.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jasonwj.snailpay.config.PayIn4Properties;
import com.jasonwj.snailpay.dto.MerchantDtos.CheckoutCreatedResponse;
import com.jasonwj.snailpay.dto.MerchantDtos.CreateCheckoutRequest;
import com.jasonwj.snailpay.dto.MerchantDtos.ItemDto;
import com.jasonwj.snailpay.dto.MerchantDtos.MerchantCheckoutStatus;
import com.jasonwj.snailpay.enums.CheckoutStatus;
import com.jasonwj.snailpay.models.CheckoutSession;
import com.jasonwj.snailpay.models.LoanRequest;
import com.jasonwj.snailpay.models.Merchant;
import com.jasonwj.snailpay.repository.CheckoutSessionRepository;
import com.jasonwj.snailpay.repository.LoanRequestRepository;
import com.jasonwj.snailpay.util.Hashing;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/** Creates checkout sessions for merchants and reads them back (by token for the shopper, by id for the merchant). */
@Service
@RequiredArgsConstructor
public class CheckoutService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_ITEMS = 50;

    private final CheckoutSessionRepository checkoutRepository;
    private final LoanRequestRepository loanRequestRepository;
    private final PayIn4Properties properties;
    private final ObjectMapper objectMapper;

    @Value("${snailpay.frontend-base-url}")
    private String frontendBaseUrl;

    public Mono<CheckoutCreatedResponse> create(Merchant merchant, CreateCheckoutRequest request) {
        validate(merchant, request);

        // The token is the shopper's only credential for this page, so it is random and only its hash is stored.
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        CheckoutSession session = new CheckoutSession();
        session.setMerchantId(merchant.getId());
        session.setTokenHash(Hashing.sha256Hex(token));
        session.setOrderReference(request.orderReference().trim());
        session.setAmountCents(request.amountCents());
        session.setDescription(request.description().trim());
        session.setItems(writeItems(request.items()));
        session.setSuccessUrl(request.successUrl());
        session.setCancelUrl(request.cancelUrl());
        session.setExpiresAt(Instant.now().plus(properties.checkoutTtl()));

        return checkoutRepository.save(session).map(saved -> new CheckoutCreatedResponse(
                saved.getId(),
                frontendBaseUrl.replaceAll("/+$", "") + "/checkout/" + token,
                saved.getExpiresAt()));
    }

    /** 404 when the token is unknown. An OPEN checkout past its expiry is marked EXPIRED and reported as 410. */
    public Mono<CheckoutSession> findOpenOrKnownByToken(String token) {
        return checkoutRepository.findByTokenHash(Hashing.sha256Hex(token))
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Checkout not found")))
                .flatMap(this::expireIfDue)
                .flatMap(session -> session.getStatus() == CheckoutStatus.EXPIRED
                        ? Mono.error(new ResponseStatusException(HttpStatus.GONE, "This checkout has expired"))
                        : Mono.just(session));
    }

    public Mono<MerchantCheckoutStatus> statusForMerchant(Merchant merchant, UUID checkoutId) {
        return checkoutRepository.findByIdAndMerchantId(checkoutId, merchant.getId())
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Checkout not found")))
                .flatMap(this::expireIfDue)
                .flatMap(session -> loanRequestRepository.findLatestByCheckoutSessionId(session.getId())
                        .map(request -> toStatus(session, request))
                        .defaultIfEmpty(toStatus(session, null)));
    }

    public List<ItemDto> readItems(CheckoutSession session) {
        try {
            return objectMapper.readValue(session.getItems(), new TypeReference<List<ItemDto>>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored checkout items are not valid JSON", e);
        }
    }

    private Mono<CheckoutSession> expireIfDue(CheckoutSession session) {
        if (session.getStatus() == CheckoutStatus.OPEN && session.getExpiresAt().isBefore(Instant.now())) {
            return checkoutRepository.expire(session.getId()).map(rows -> {
                session.setStatus(CheckoutStatus.EXPIRED);
                return session;
            });
        }
        return Mono.just(session);
    }

    private static MerchantCheckoutStatus toStatus(CheckoutSession session, LoanRequest request) {
        return new MerchantCheckoutStatus(session.getId(), session.getOrderReference(), session.getAmountCents(),
                session.getStatus(),
                request == null ? null : request.getId(),
                request == null ? null : request.getStatus().name());
    }

    private void validate(Merchant merchant, CreateCheckoutRequest r) {
        if (r == null || blank(r.orderReference()) || r.orderReference().length() > 64) {
            throw unprocessable("orderReference is required (max 64 characters)");
        }
        if (blank(r.description()) || r.description().length() > 200) {
            throw unprocessable("description is required (max 200 characters)");
        }
        if (r.currency() == null || !"USD".equalsIgnoreCase(r.currency())) {
            throw unprocessable("Only USD is supported");
        }
        if (r.amountCents() < properties.minAmountCents() || r.amountCents() > properties.maxAmountCents()) {
            throw unprocessable("amountCents must be between " + properties.minAmountCents()
                    + " and " + properties.maxAmountCents());
        }
        if (r.items() == null || r.items().isEmpty() || r.items().size() > MAX_ITEMS) {
            throw unprocessable("items must have between 1 and " + MAX_ITEMS + " entries");
        }
        long sum = 0;
        for (ItemDto item : r.items()) {
            if (item == null || blank(item.name()) || item.name().length() > 120
                    || item.quantity() < 1 || item.quantity() > 1000 || item.unitPriceCents() < 0) {
                throw unprocessable("Each item needs a name, a quantity of at least 1 and a non-negative unitPriceCents");
            }
            sum += item.unitPriceCents() * item.quantity();
        }
        if (sum != r.amountCents()) {
            throw unprocessable("amountCents must equal the sum of the items");
        }
        requireOrigin(merchant, r.successUrl(), "successUrl");
        requireOrigin(merchant, r.cancelUrl(), "cancelUrl");
    }

    // Comparing parsed origins, not startsWith: "https://shop.example.evil.com" must not pass for "https://shop.example".
    private static void requireOrigin(Merchant merchant, String url, String field) {
        try {
            URI given = URI.create(url == null ? "" : url);
            URI allowed = URI.create(merchant.getRedirectOrigin());
            boolean same = given.getScheme() != null && given.getHost() != null
                    && given.getScheme().equalsIgnoreCase(allowed.getScheme())
                    && given.getHost().equalsIgnoreCase(allowed.getHost())
                    && given.getPort() == allowed.getPort();
            if (!same) {
                throw unprocessable(field + " must be on " + merchant.getRedirectOrigin());
            }
        } catch (IllegalArgumentException e) {
            throw unprocessable(field + " is not a valid URL");
        }
    }

    private String writeItems(List<ItemDto> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static ResponseStatusException unprocessable(String message) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, message);
    }
}
