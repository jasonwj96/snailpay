package com.jasonwj.snailpay.models;

import java.time.LocalDate;

public record ScheduledInstallment(int number, LocalDate dueDate, long amountCents) {
}
