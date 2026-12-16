package com.jasonwj.snailpay.models;

/** chargeKey makes the charge idempotent at the processor: the same key never charges twice. */
public record ChargeCommand(String chargeKey, String processorToken, long amountCents, String currency, String description) {
}
