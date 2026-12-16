package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.ChargeStatus;

public record ChargeResult(ChargeStatus status, String reference) {

    public static ChargeResult unknown() {
        return new ChargeResult(ChargeStatus.UNKNOWN, null);
    }
}
