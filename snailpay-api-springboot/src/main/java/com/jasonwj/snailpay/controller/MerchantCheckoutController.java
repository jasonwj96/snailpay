package com.jasonwj.snailpay.controller;

import com.jasonwj.snailpay.config.PayIn4Properties;
import com.jasonwj.snailpay.dto.MerchantDtos.CheckoutCreatedResponse;
import com.jasonwj.snailpay.dto.MerchantDtos.CreateCheckoutRequest;
import com.jasonwj.snailpay.dto.MerchantDtos.MerchantCheckoutStatus;
import com.jasonwj.snailpay.dto.MerchantDtos.MerchantConfig;
import com.jasonwj.snailpay.service.CheckoutService;
import com.jasonwj.snailpay.service.MerchantAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.UUID;

/** Server-to-server API for stores. Authenticated by "Authorization: Bearer <secret key>", never from a browser. */
@RestController
@RequestMapping("/merchant/v1")
@RequiredArgsConstructor
public class MerchantCheckoutController {

    private final MerchantAuthService merchantAuthService;
    private final CheckoutService checkoutService;
    private final PayIn4Properties properties;

    @GetMapping("/config")
    public Mono<MerchantConfig> config(ServerHttpRequest http) {
        return merchantAuthService.authenticate(http.getHeaders())
                .map(merchant -> new MerchantConfig(properties.minAmountCents(), properties.maxAmountCents()));
    }

    @PostMapping("/checkouts")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<CheckoutCreatedResponse> create(ServerHttpRequest http, @RequestBody CreateCheckoutRequest body) {
        return merchantAuthService.authenticate(http.getHeaders())
                .flatMap(merchant -> checkoutService.create(merchant, body));
    }

    // The store calls this when the shopper comes back. Trust this, not the redirect's query string.
    @GetMapping("/checkouts/{checkoutId}")
    public Mono<MerchantCheckoutStatus> status(ServerHttpRequest http, @PathVariable UUID checkoutId) {
        return merchantAuthService.authenticate(http.getHeaders())
                .flatMap(merchant -> checkoutService.statusForMerchant(merchant, checkoutId));
    }
}
