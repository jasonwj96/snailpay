package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.DecisionOutcome;

import java.util.List;

public record DecisionResult(DecisionOutcome outcome, List<String> reasonCodes, String ruleSetVersion) {
}
