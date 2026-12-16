package com.jasonwj.snailpay.models;

public record DecisionInput(long amountCents, long availableCents, int openPlans, boolean pastDue, int completedPlans) {
}
