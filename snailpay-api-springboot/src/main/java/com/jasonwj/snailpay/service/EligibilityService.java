package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.config.PayIn4Properties;
import com.jasonwj.snailpay.enums.BlockerAction;
import com.jasonwj.snailpay.models.AccountSnapshot;
import com.jasonwj.snailpay.models.CustomerFacts;
import com.jasonwj.snailpay.models.EligibilityBlocker;
import com.jasonwj.snailpay.models.EligibilityResult;
import com.jasonwj.snailpay.repository.PaymentMethodRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Can this customer use Pay in 4 for this order? Returns every reason that applies,
 * each with the action that fixes it, so the screen can explain instead of just refusing.
 */
@Service
@RequiredArgsConstructor
public class EligibilityService {

    private final LoanAccountQueries queries;
    private final PaymentMethodRepository paymentMethodRepository;
    private final SanctionsScreening sanctionsScreening;
    private final PayIn4Properties properties;

    /** Everything that makes this customer ineligible, limit and plan rules included. */
    public Mono<EligibilityResult> evaluate(UUID customerId, long amountCents) {
        return accountBlockers(customerId).flatMap(blockers ->
                queries.limitOrDefault(customerId)
                        .flatMap(limit -> queries.snapshot(customerId, limit))
                        .map(snapshot -> {
                            List<EligibilityBlocker> all = new ArrayList<>(blockers);
                            all.addAll(limitBlockers(snapshot, amountCents));
                            return new EligibilityResult(all.isEmpty(), snapshot.availableCents(), all);
                        }));
    }

    /** Blockers about the person and their account. The limit and plan rules are the decision engine's job at submit time. */
    public Mono<List<EligibilityBlocker>> accountBlockers(UUID customerId) {
        Mono<CustomerFacts> facts = queries.customerFacts(customerId);
        Mono<Long> methods = paymentMethodRepository.findActiveByCustomerId(customerId).count();
        Mono<Boolean> sanctions = sanctionsScreening.isClear(customerId);
        return Mono.zip(facts, methods, sanctions).map(t -> {
            CustomerFacts f = t.getT1();
            List<EligibilityBlocker> out = new ArrayList<>();
            if (!"ACTIVE".equals(f.status())) {
                out.add(new EligibilityBlocker("ACCOUNT_NOT_ACTIVE",
                        "Your account isn't active yet, so you can't use Snailpay to pay.", BlockerAction.ONBOARDING));
            }
            if (!"VERIFIED".equals(f.kycStatus()) || f.dateOfBirth() == null) {
                out.add(new EligibilityBlocker("IDENTITY_NOT_VERIFIED",
                        "We need to finish verifying your identity first.", BlockerAction.ONBOARDING));
            }
            if (!f.emailVerified() || !f.phoneVerified()) {
                out.add(new EligibilityBlocker("CONTACT_NOT_VERIFIED",
                        "Please verify your email and phone number first.", BlockerAction.ONBOARDING));
            }
            if (f.dateOfBirth() != null
                    && Period.between(f.dateOfBirth(), LocalDate.now(properties.zone())).getYears() < 18) {
                out.add(new EligibilityBlocker("UNDER_AGE",
                        "You must be at least 18 to use Snailpay.", BlockerAction.NONE));
            }
            // No address on file counts as supported: identity checks already collect one.
            if (f.state() != null && properties.unsupportedStates().stream()
                    .anyMatch(s -> s.equalsIgnoreCase(f.state().trim().toUpperCase(Locale.ROOT)))) {
                out.add(new EligibilityBlocker("STATE_NOT_SUPPORTED",
                        "Pay in 4 isn't available in your state yet.", BlockerAction.RETURN_TO_STORE));
            }
            if (!t.getT3()) {
                out.add(new EligibilityBlocker("NOT_ELIGIBLE",
                        "We can't offer Pay in 4 to this account.", BlockerAction.RETURN_TO_STORE));
            }
            if (t.getT2() == 0) {
                out.add(new EligibilityBlocker("NO_PAYMENT_METHOD",
                        "Add a debit or credit card to pay your installments.", BlockerAction.ADD_PAYMENT_METHOD));
            }
            return out;
        });
    }

    private List<EligibilityBlocker> limitBlockers(AccountSnapshot s, long amountCents) {
        List<EligibilityBlocker> out = new ArrayList<>();
        if (s.pastDue()) {
            out.add(new EligibilityBlocker("PAST_DUE",
                    "You have a payment that's past due. Pay it before starting a new plan.", BlockerAction.RETURN_TO_STORE));
        }
        if (s.openPlans() >= properties.maxOpenPlans()) {
            out.add(new EligibilityBlocker("TOO_MANY_OPEN_PLANS",
                    "You've reached the maximum number of open plans.", BlockerAction.RETURN_TO_STORE));
        }
        if (s.availableCents() <= 0) {
            out.add(new EligibilityBlocker("NO_AVAILABLE_LIMIT",
                    "You don't have any spending limit available right now.", BlockerAction.RETURN_TO_STORE));
        } else if (amountCents > s.availableCents()) {
            out.add(new EligibilityBlocker("AMOUNT_EXCEEDS_LIMIT",
                    "This order is more than your available spending limit.", BlockerAction.RETURN_TO_STORE));
        }
        return out;
    }
}
