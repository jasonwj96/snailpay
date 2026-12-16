package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.models.PaymentMethod;
import com.jasonwj.snailpay.repository.PaymentMethodRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Year;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentMethodService {

    private record TestCard(String brand, String last4) {
    }

    // Matches FakePaymentProcessor: 4242 succeeds, 0002 declines, 0341 times out.
    private static final List<TestCard> TEST_CARDS = List.of(
            new TestCard("VISA", "4242"),
            new TestCard("VISA", "0002"),
            new TestCard("MASTERCARD", "0341"));

    private final PaymentMethodRepository repository;

    public Flux<PaymentMethod> list(UUID customerId) {
        return repository.findActiveByCustomerId(customerId);
    }

    /** DEV ONLY (called from DevController): adds the three test cards that the customer doesn't have yet. */
    public Flux<PaymentMethod> addTestCards(UUID customerId) {
        return repository.findActiveByCustomerId(customerId).collectList().flatMapMany(existing -> {
            boolean first = existing.isEmpty();
            return Flux.fromIterable(TEST_CARDS)
                    .filter(card -> existing.stream().noneMatch(m -> m.getLast4().equals(card.last4())))
                    .index()
                    .concatMap(tuple -> {
                        TestCard card = tuple.getT2();
                        PaymentMethod method = new PaymentMethod();
                        method.setCustomerId(customerId);
                        method.setBrand(card.brand());
                        method.setLast4(card.last4());
                        method.setExpMonth(12);
                        method.setExpYear(Year.now().getValue() + 3);
                        method.setProcessorToken("tok_test_" + card.last4());
                        method.setDefaultMethod(first && tuple.getT1() == 0);
                        return repository.save(method);
                    });
        });
    }
}
