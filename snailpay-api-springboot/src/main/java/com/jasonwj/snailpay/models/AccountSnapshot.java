package com.jasonwj.snailpay.models;

/** What the customer currently owes and may still borrow. Read inside the limit lock when deciding. */
public record AccountSnapshot(
        long limitCents,
        long exposureCents,
        int openPlans,
        boolean pastDue,
        int requestsLast24h,
        int completedPlans
) {
    public long availableCents() {
        return Math.max(0, limitCents - exposureCents);
    }
}
