package com.jasonwj.snailpay.models;

import com.jasonwj.snailpay.enums.BlockerAction;

public record EligibilityBlocker(String code, String message, BlockerAction action) {
}
