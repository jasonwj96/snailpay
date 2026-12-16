package com.jasonwj.snailpay.service;

import com.jasonwj.snailpay.config.PayIn4Properties;
import com.jasonwj.snailpay.enums.DecisionOutcome;
import com.jasonwj.snailpay.models.DecisionInput;
import com.jasonwj.snailpay.models.DecisionResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Rule-based decision, v1. Pure: same input, same answer, no database. The caller
 * stores the input and the result so any decision can be explained later.
 */
@Component
@RequiredArgsConstructor
public class DecisionEngine {

    public static final String PAST_DUE = "PAST_DUE";
    public static final String TOO_MANY_OPEN_PLANS = "TOO_MANY_OPEN_PLANS";
    public static final String LIMIT_EXCEEDED = "LIMIT_EXCEEDED";
    public static final String REVIEW_HIGH_FIRST_PLAN = "REVIEW_HIGH_FIRST_PLAN";
    public static final String RULES_PASSED = "RULES_PASSED";

    private final PayIn4Properties properties;

    public DecisionResult decide(DecisionInput input) {
        List<String> declines = new ArrayList<>();
        if (input.pastDue()) {
            declines.add(PAST_DUE);
        }
        if (input.openPlans() >= properties.maxOpenPlans()) {
            declines.add(TOO_MANY_OPEN_PLANS);
        }
        if (input.amountCents() > input.availableCents()) {
            declines.add(LIMIT_EXCEEDED);
        }
        if (!declines.isEmpty()) {
            return new DecisionResult(DecisionOutcome.DECLINED, declines, properties.ruleSetVersion());
        }
        boolean firstEver = input.completedPlans() == 0 && input.openPlans() == 0;
        if (firstEver && input.amountCents() > properties.reviewThresholdCents()) {
            return new DecisionResult(DecisionOutcome.PENDING_REVIEW, List.of(REVIEW_HIGH_FIRST_PLAN),
                    properties.ruleSetVersion());
        }
        return new DecisionResult(DecisionOutcome.APPROVED, List.of(RULES_PASSED), properties.ruleSetVersion());
    }
}
