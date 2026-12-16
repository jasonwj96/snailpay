package com.jasonwj.snailpay.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jasonwj.snailpay.config.PayIn4Properties;
import com.jasonwj.snailpay.dto.PayIn4Dtos.CheckoutView;
import com.jasonwj.snailpay.dto.PayIn4Dtos.PaymentMethodView;
import com.jasonwj.snailpay.dto.PayIn4Dtos.ResultResponse;
import com.jasonwj.snailpay.dto.PayIn4Dtos.ScheduleView;
import com.jasonwj.snailpay.dto.PayIn4Dtos.ScreenResponse;
import com.jasonwj.snailpay.dto.PayIn4Dtos.SubmitRequest;
import com.jasonwj.snailpay.dto.PayIn4Dtos.TermsView;
import com.jasonwj.snailpay.enums.CheckoutStatus;
import com.jasonwj.snailpay.enums.ConsentType;
import com.jasonwj.snailpay.enums.DecisionOutcome;
import com.jasonwj.snailpay.enums.InstallmentStatus;
import com.jasonwj.snailpay.enums.LoanRequestStatus;
import com.jasonwj.snailpay.enums.ResultOutcome;
import com.jasonwj.snailpay.models.AccountSnapshot;
import com.jasonwj.snailpay.models.ChargeCommand;
import com.jasonwj.snailpay.models.ChargeResult;
import com.jasonwj.snailpay.models.CheckoutSession;
import com.jasonwj.snailpay.models.DecisionInput;
import com.jasonwj.snailpay.models.DecisionResult;
import com.jasonwj.snailpay.models.EligibilityBlocker;
import com.jasonwj.snailpay.models.LoanDecision;
import com.jasonwj.snailpay.models.LoanInstallment;
import com.jasonwj.snailpay.models.LoanPlan;
import com.jasonwj.snailpay.models.LoanRequest;
import com.jasonwj.snailpay.models.PaymentMethod;
import com.jasonwj.snailpay.models.ScheduledInstallment;
import com.jasonwj.snailpay.repository.CheckoutSessionRepository;
import com.jasonwj.snailpay.repository.LoanDecisionRepository;
import com.jasonwj.snailpay.repository.LoanInstallmentRepository;
import com.jasonwj.snailpay.repository.LoanPlanRepository;
import com.jasonwj.snailpay.repository.LoanRequestRepository;
import com.jasonwj.snailpay.repository.MerchantRepository;
import com.jasonwj.snailpay.repository.PaymentMethodRepository;
import com.jasonwj.snailpay.util.InstallmentScheduler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Pay in 4 flow for one customer: show the screen, take the submission, decide, charge the
 * first payment, create the plan.
 *
 * Order of events on submit (the order matters):
 *   1. transaction 1: lock the customer's limit, decide, store request + decision + consents. Committed.
 *   2. charge the first payment at the processor (outside any transaction; it is a network call).
 *   3. transaction 2: mark the request ACCEPTED and create the plan, or mark it FAILED_PAYMENT.
 * If step 2 gives no clear answer the request stays APPROVED (shown as PROCESSING) and
 * PaymentReconciliationJob settles it later. We never guess "failed" when we don't know.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayIn4Service {

    private final CheckoutService checkoutService;
    private final CheckoutSessionRepository checkoutRepository;
    private final MerchantRepository merchantRepository;
    private final LoanRequestRepository loanRequestRepository;
    private final LoanDecisionRepository loanDecisionRepository;
    private final LoanPlanRepository loanPlanRepository;
    private final LoanInstallmentRepository loanInstallmentRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final EligibilityService eligibilityService;
    private final LoanAccountQueries queries;
    private final DecisionEngine decisionEngine;
    private final PaymentProcessor paymentProcessor;
    private final ConsentRecorder consentRecorder;
    private final TransactionalOperator tx;
    private final PayIn4Properties properties;
    private final ObjectMapper objectMapper;

    // ------------------------------------------------------------------ screen

    public Mono<ScreenResponse> screen(UUID customerId, String token) {
        return checkoutService.findOpenOrKnownByToken(token)
                .flatMap(checkout -> ensureOwner(checkout, customerId))
                .flatMap(checkout -> {
                    Mono<String> merchantName = merchantRepository.findById(checkout.getMerchantId())
                            .map(m -> m.getName()).defaultIfEmpty("the store");
                    Mono<List<PaymentMethodView>> methods = paymentMethodRepository.findActiveByCustomerId(customerId)
                            .map(PayIn4Service::toView).collectList();
                    Mono<ResultResponse> existing = existingResult(checkout, customerId);
                    return Mono.zip(
                            merchantName,
                            eligibilityService.evaluate(customerId, checkout.getAmountCents()),
                            methods,
                            existing.map(java.util.Optional::of).defaultIfEmpty(java.util.Optional.empty())
                    ).map(t -> {
                        ScheduleView schedule = scheduleFor(checkout.getAmountCents(), today());
                        CheckoutView view = new CheckoutView(checkout.getId(), t.getT1(), checkout.getDescription(),
                                checkout.getAmountCents(), checkout.getCurrency(), checkoutService.readItems(checkout),
                                checkout.getExpiresAt());
                        TermsView terms = new TermsView(properties.planTermsVersion(),
                                properties.paymentAuthorizationVersion(), properties.lenderName());
                        return new ScreenResponse(view, t.getT2(), schedule, t.getT3(), terms, t.getT4().orElse(null));
                    });
                });
    }

    // ------------------------------------------------------------------ submit

    public Mono<ResultResponse> submit(UUID customerId, SubmitRequest req, String forwardedFor, String userAgent) {
        if (req == null || blank(req.token()) || req.paymentMethodId() == null || blank(req.scheduleVersion())
                || blank(req.idempotencyKey()) || req.idempotencyKey().length() > 100) {
            return Mono.error(new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "token, paymentMethodId, scheduleVersion and idempotencyKey are required"));
        }
        if (!req.acceptPlanTerms() || !req.authorizeRecurringPayments()) {
            return Mono.error(new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Both agreements must be accepted"));
        }
        // Same key from the same customer is a replay of the same submission: answer with what happened.
        return loanRequestRepository.findByCustomerIdAndIdempotencyKey(customerId, req.idempotencyKey())
                .flatMap(this::resultFor)
                .switchIfEmpty(Mono.defer(() -> submitNew(customerId, req, forwardedFor, userAgent)));
    }

    private Mono<ResultResponse> submitNew(UUID customerId, SubmitRequest req, String forwardedFor, String userAgent) {
        return checkoutService.findOpenOrKnownByToken(req.token())
                .flatMap(checkout -> ensureOwner(checkout, customerId))
                .flatMap(checkout -> {
                    if (checkout.getStatus() != CheckoutStatus.OPEN) {
                        return Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                "This checkout is no longer open"));
                    }
                    return eligibilityService.accountBlockers(customerId).flatMap(blockers -> {
                        if (!blockers.isEmpty()) {
                            return Mono.just(notEligible(blockers));
                        }
                        return paymentMethodRepository.findActiveByIdAndCustomerId(req.paymentMethodId(), customerId)
                                .flatMap(method -> decideAndCharge(customerId, req, checkout, method, forwardedFor, userAgent))
                                .switchIfEmpty(Mono.fromSupplier(() -> new ResultResponse(
                                        ResultOutcome.INVALID_PAYMENT_METHOD, null,
                                        "That payment method isn't available. Choose another card.",
                                        List.of(), null, true, null)));
                    });
                });
    }

    private Mono<ResultResponse> decideAndCharge(UUID customerId, SubmitRequest req, CheckoutSession checkout,
                                                 PaymentMethod method, String forwardedFor, String userAgent) {
        LocalDate start = today();
        List<ScheduledInstallment> schedule = InstallmentScheduler.schedule(checkout.getAmountCents(), start);
        if (!InstallmentScheduler.version(schedule).equals(req.scheduleVersion())) {
            // Dates moved (midnight passed) or the amounts changed since the customer reviewed them.
            return Mono.just(new ResultResponse(ResultOutcome.SCHEDULE_CHANGED, null,
                    "Your payment dates have changed. Please review the new schedule.",
                    List.of(), new ScheduleView(InstallmentScheduler.version(schedule), schedule), true, null));
        }

        Mono<LoanRequest> decided = decideInTransaction(customerId, req, checkout, method, schedule, start,
                forwardedFor, userAgent)
                .as(tx::transactional);

        return decided
                .onErrorResume(DuplicateKeyException.class, e ->
                        // Lost a race: either the same submission arrived twice, or another live request exists.
                        loanRequestRepository.findByCustomerIdAndIdempotencyKey(customerId, req.idempotencyKey())
                                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                        "A request for this checkout is already in progress"))))
                .flatMap(request -> request.getStatus() == LoanRequestStatus.APPROVED
                        ? chargeFirstPayment(request, method).then(Mono.defer(() -> loanRequestRepository.findById(request.getId())))
                        : Mono.just(request))
                .flatMap(this::resultFor);
    }

    // Transaction 1. Everything here commits or rolls back together.
    private Mono<LoanRequest> decideInTransaction(UUID customerId, SubmitRequest req, CheckoutSession checkout,
                                                  PaymentMethod method, List<ScheduledInstallment> schedule,
                                                  LocalDate start, String forwardedFor, String userAgent) {
        return queries.lockLimit(customerId)
                .flatMap(limit -> queries.snapshot(customerId, limit))
                .flatMap(snapshot -> {
                    if (snapshot.requestsLast24h() >= properties.maxRequestsPer24h()) {
                        return Mono.error(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                                "Too many requests. Try again later."));
                    }
                    DecisionInput input = new DecisionInput(checkout.getAmountCents(), snapshot.availableCents(),
                            snapshot.openPlans(), snapshot.pastDue(), snapshot.completedPlans());
                    DecisionResult decision = decisionEngine.decide(input);

                    LoanRequest request = new LoanRequest();
                    request.setCustomerId(customerId);
                    request.setCheckoutSessionId(checkout.getId());
                    request.setPaymentMethodId(method.getId());
                    request.setAmountCents(checkout.getAmountCents());
                    request.setFirstPaymentCents(schedule.get(0).amountCents());
                    request.setScheduleStartDate(start);
                    request.setDescription(checkout.getDescription());
                    request.setStatus(statusFor(decision.outcome()));
                    request.setIdempotencyKey(req.idempotencyKey());
                    if (decision.outcome() != DecisionOutcome.APPROVED) {
                        request.setDecidedAt(Instant.now());
                    }

                    return loanRequestRepository.save(request).flatMap(saved -> {
                        LoanDecision row = new LoanDecision();
                        row.setLoanRequestId(saved.getId());
                        row.setOutcome(decision.outcome());
                        row.setRuleSetVersion(decision.ruleSetVersion());
                        row.setReasonCodes(String.join(",", decision.reasonCodes()));
                        row.setInputs(inputsJson(input, snapshot));
                        return loanDecisionRepository.save(row)
                                .then(consentRecorder.record(customerId, ConsentType.PLAN_TERMS,
                                        properties.planTermsVersion(), forwardedFor, userAgent))
                                .then(consentRecorder.record(customerId, ConsentType.RECURRING_PAYMENT_AUTHORIZATION,
                                        properties.paymentAuthorizationVersion(), forwardedFor, userAgent))
                                .then(checkoutRepository.bind(checkout.getId(), customerId,
                                        checkoutStatusFor(decision.outcome()).name()))
                                .thenReturn(saved);
                    });
                });
    }

    // Step 2. Never throws: any transport problem is "we don't know", not "it failed".
    private Mono<Void> chargeFirstPayment(LoanRequest request, PaymentMethod method) {
        ChargeCommand command = new ChargeCommand(request.getId().toString(), method.getProcessorToken(),
                request.getFirstPaymentCents(), "USD", request.getDescription());
        return paymentProcessor.charge(command)
                .onErrorResume(e -> {
                    log.warn("Charge for request {} gave no clear answer: {}", request.getId(), e.toString());
                    return Mono.just(ChargeResult.unknown());
                })
                .flatMap(result -> applyChargeResult(request.getId(), result))
                .onErrorResume(e -> {
                    // Finalizing failed (database trouble). The request stays APPROVED; the reconciliation job retries.
                    log.error("Could not finalize request {}", request.getId(), e);
                    return Mono.empty();
                });
    }

    /** Shared by the request thread and the reconciliation job. UNKNOWN / NOT_FOUND change nothing. */
    public Mono<Void> applyChargeResult(UUID requestId, ChargeResult result) {
        return switch (result.status()) {
            case SUCCEEDED -> finalizeAccepted(requestId);
            case DECLINED -> finalizeFailed(requestId);
            case UNKNOWN, NOT_FOUND -> Mono.empty();
        };
    }

    // Transaction 2a.
    public Mono<Void> finalizeAccepted(UUID requestId) {
        return loanRequestRepository.transition(requestId, "APPROVED", "ACCEPTED")
                // 0 rows: someone else already finalized it. Nothing more to do.
                .filter(rows -> rows == 1)
                .flatMap(rows -> loanRequestRepository.findById(requestId))
                .flatMap(request -> {
                    LoanPlan plan = new LoanPlan();
                    plan.setLoanRequestId(request.getId());
                    plan.setCustomerId(request.getCustomerId());
                    plan.setTotalCents(request.getAmountCents());
                    return loanPlanRepository.save(plan).flatMap(saved -> {
                        List<LoanInstallment> rowsToSave = new ArrayList<>();
                        for (ScheduledInstallment s : InstallmentScheduler.schedule(request.getAmountCents(),
                                request.getScheduleStartDate())) {
                            LoanInstallment i = new LoanInstallment();
                            i.setPlanId(saved.getId());
                            i.setNumber(s.number());
                            i.setDueDate(s.dueDate());
                            i.setAmountCents(s.amountCents());
                            if (s.number() == 1) {
                                i.setStatus(InstallmentStatus.PAID);
                                i.setPaidAt(Instant.now());
                            }
                            rowsToSave.add(i);
                        }
                        return loanInstallmentRepository.saveAll(rowsToSave).then();
                    }).then(checkoutRepository.complete(request.getCheckoutSessionId()));
                })
                .then()
                .as(tx::transactional);
    }

    // Transaction 2b.
    public Mono<Void> finalizeFailed(UUID requestId) {
        return loanRequestRepository.transition(requestId, "APPROVED", "FAILED_PAYMENT").then()
                .as(tx::transactional);
    }

    // ------------------------------------------------------------------ status / result

    public Mono<ResultResponse> status(UUID customerId, UUID requestId) {
        return loanRequestRepository.findByIdAndCustomerId(requestId, customerId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found")))
                .flatMap(this::resultFor);
    }

    private Mono<ResultResponse> existingResult(CheckoutSession checkout, UUID customerId) {
        return loanRequestRepository.findLatestByCheckoutSessionId(checkout.getId())
                .filter(r -> r.getCustomerId().equals(customerId))
                // A failed payment is shown as a normal screen with a retry, not as a finished result.
                .filter(r -> r.getStatus() != LoanRequestStatus.FAILED_PAYMENT)
                .flatMap(this::resultFor);
    }

    private Mono<ResultResponse> resultFor(LoanRequest request) {
        return checkoutRepository.findById(request.getCheckoutSessionId()).flatMap(checkout ->
                switch (request.getStatus()) {
                    case ACCEPTED -> loanPlanRepository.findByLoanRequestId(request.getId())
                            .flatMap(plan -> loanInstallmentRepository.findByPlanIdOrdered(plan.getId()).collectList())
                            .map(rows -> {
                                List<ScheduledInstallment> schedule = rows.stream()
                                        .map(i -> new ScheduledInstallment(i.getNumber(), i.getDueDate(), i.getAmountCents()))
                                        .toList();
                                return new ResultResponse(ResultOutcome.ACCEPTED, request.getId(),
                                        "Your plan is set up. The first payment has been taken.", List.of(),
                                        new ScheduleView(InstallmentScheduler.version(schedule), schedule), false,
                                        returnUrl(checkout.getSuccessUrl(), checkout, "ACCEPTED"));
                            });
                    case SUBMITTED, APPROVED -> Mono.just(new ResultResponse(ResultOutcome.PROCESSING, request.getId(),
                            "We're confirming your first payment. This usually takes a few seconds.", List.of(),
                            null, false, null));
                    case DECLINED -> loanDecisionRepository.findLatestByLoanRequestId(request.getId())
                            .map(d -> new ResultResponse(ResultOutcome.DECLINED, request.getId(),
                                    "We can't offer a Pay in 4 plan for this order right now.",
                                    reasonTexts(d.getReasonCodes()), null, false,
                                    returnUrl(checkout.getCancelUrl(), checkout, "DECLINED")));
                    case PENDING_REVIEW -> Mono.just(new ResultResponse(ResultOutcome.PENDING_REVIEW, request.getId(),
                            "We're reviewing your request. We'll email you once we have an answer, and the store will hold your order until then.",
                            List.of(), null, false, returnUrl(checkout.getCancelUrl(), checkout, "PENDING_REVIEW")));
                    case FAILED_PAYMENT, EXPIRED -> Mono.just(new ResultResponse(ResultOutcome.FAILED_PAYMENT,
                            request.getId(),
                            "We couldn't take your first payment. No plan was created and you haven't been charged. Try another card.",
                            List.of(), null, true, null));
                });
    }

    // ------------------------------------------------------------------ helpers

    private Mono<CheckoutSession> ensureOwner(CheckoutSession checkout, UUID customerId) {
        if (checkout.getCustomerId() != null && !checkout.getCustomerId().equals(customerId)) {
            return Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This checkout belongs to a different account"));
        }
        return Mono.just(checkout);
    }

    private ScheduleView scheduleFor(long amountCents, LocalDate start) {
        List<ScheduledInstallment> schedule = InstallmentScheduler.schedule(amountCents, start);
        return new ScheduleView(InstallmentScheduler.version(schedule), schedule);
    }

    private LocalDate today() {
        return LocalDate.now(properties.zone());
    }

    private static ResultResponse notEligible(List<EligibilityBlocker> blockers) {
        return new ResultResponse(ResultOutcome.NOT_ELIGIBLE, null,
                blockers.get(0).message(), blockers.stream().map(EligibilityBlocker::message).toList(),
                null, false, null);
    }

    private static LoanRequestStatus statusFor(DecisionOutcome outcome) {
        return switch (outcome) {
            case APPROVED -> LoanRequestStatus.APPROVED;
            case DECLINED -> LoanRequestStatus.DECLINED;
            case PENDING_REVIEW -> LoanRequestStatus.PENDING_REVIEW;
        };
    }

    private static CheckoutStatus checkoutStatusFor(DecisionOutcome outcome) {
        return switch (outcome) {
            case APPROVED -> CheckoutStatus.OPEN;
            case DECLINED -> CheckoutStatus.DECLINED;
            case PENDING_REVIEW -> CheckoutStatus.PENDING_REVIEW;
        };
    }

    private static PaymentMethodView toView(PaymentMethod m) {
        return new PaymentMethodView(m.getId(), m.getBrand(), m.getLast4(), m.getExpMonth(), m.getExpYear(),
                m.isDefaultMethod());
    }

    // The customer is told the real reasons for a decline, in plain words.
    private static List<String> reasonTexts(String codes) {
        List<String> out = new ArrayList<>();
        for (String code : codes.split(",")) {
            switch (code.trim()) {
                case DecisionEngine.PAST_DUE -> out.add("You have a payment that's past due.");
                case DecisionEngine.TOO_MANY_OPEN_PLANS -> out.add("You've reached the maximum number of open plans.");
                case DecisionEngine.LIMIT_EXCEEDED -> out.add("This order is more than your available spending limit.");
                default -> {
                }
            }
        }
        return out;
    }

    // Adds what happened to the store's return URL so the store can show a sensible page.
    // The store must still confirm with the merchant API: this query string can be edited by anyone.
    private static String returnUrl(String base, CheckoutSession checkout, String status) {
        return UriComponentsBuilder.fromUriString(base)
                .queryParam("snailpay_checkout", checkout.getId())
                .queryParam("snailpay_status", status)
                .build().toUriString();
    }

    private String inputsJson(DecisionInput input, AccountSnapshot snapshot) {
        try {
            return objectMapper.writeValueAsString(Map.of("input", input, "snapshot", snapshot));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
