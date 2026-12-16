package com.jasonwj.snailpay.util;

import com.jasonwj.snailpay.models.ScheduledInstallment;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The Pay in 4 schedule: four payments, the first on the start date, then one
 * every 14 days. Works in whole cents. Each payment is the total divided by 4,
 * rounded down; the leftover cents (at most 3) go to payment 1, so the payments
 * always add up to exactly the total.
 */
public final class InstallmentScheduler {

    public static final int COUNT = 4;
    public static final int INTERVAL_DAYS = 14;

    private InstallmentScheduler() {
    }

    public static List<ScheduledInstallment> schedule(long totalCents, LocalDate start) {
        if (totalCents < COUNT) {
            throw new IllegalArgumentException("Total must be at least " + COUNT + " cents");
        }
        long base = totalCents / COUNT;
        long remainder = totalCents % COUNT;

        List<ScheduledInstallment> installments = new ArrayList<>(COUNT);
        for (int i = 0; i < COUNT; i++) {
            long amount = i == 0 ? base + remainder : base;
            installments.add(new ScheduledInstallment(i + 1, start.plusDays((long) INTERVAL_DAYS * i), amount));
        }
        return List.copyOf(installments);
    }

    /**
     * A fingerprint of the schedule the customer was shown. If the server computes a
     * different one at submission (for example, the date rolled over), the customer
     * has to review the new schedule before anything is approved.
     */
    public static String version(List<ScheduledInstallment> schedule) {
        StringBuilder text = new StringBuilder();
        for (ScheduledInstallment item : schedule) {
            text.append(item.number()).append('|').append(item.dueDate()).append('|')
                    .append(item.amountCents()).append(';');
        }
        return Hashing.sha256Hex(text.toString()).substring(0, 16);
    }
}
