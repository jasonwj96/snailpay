package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.models.Merchant;
import com.jasonwj.snailpay.repository.MerchantRepository;
import com.jasonwj.snailpay.util.Hashing;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class MerchantAuthService {

    private static final String PREFIX = "Bearer ";

    private final MerchantRepository merchantRepository;

    /** Looks up the merchant by the SHA-256 of its Bearer key. 401 for a missing, wrong or disabled key. */
    public Mono<Merchant> authenticate(HttpHeaders headers) {
        String header = headers.getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(PREFIX) || header.length() == PREFIX.length()) {
            return Mono.error(unauthorized());
        }
        String key = header.substring(PREFIX.length()).trim();
        return merchantRepository.findByApiKeyHash(Hashing.sha256Hex(key))
                .filter(merchant -> "ACTIVE".equals(merchant.getStatus()))
                .switchIfEmpty(Mono.error(unauthorized()));
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid API key");
    }
}
