package com.jasonwj.snailpay.models;

import java.util.List;

public record EligibilityResult(boolean eligible, long availableCents, List<EligibilityBlocker> blockers) {
}
